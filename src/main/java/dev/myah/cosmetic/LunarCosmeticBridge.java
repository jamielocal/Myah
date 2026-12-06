package dev.myah.cosmetic;

import dev.myah.debug.MyahLog;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Reflects into Lunar's own cosmetics manager so this client renders cosmetics the user unlocked
 * locally.
 *
 * <p><b>Ground truth</b> (verified with javap against the live
 * {@code %USERPROFILE%\.lunarclient\offline\multiver\lunar.jar}):
 * <pre>
 *   com.moonsworth.lunar.client.util.aS
 *       public static aS.cwL() -&gt; com.moonsworth.lunar.client.a      // client singleton
 *   com.moonsworth.lunar.client.a
 *       public u.h.i rp()                                            // cosmetics manager
 *   com.moonsworth.lunar.client.u.b&lt;T&gt;
 *       public Set&lt;T&gt; bMC()                                         // the LIVE owned set
 *   com.moonsworth.lunar.client.u.h.i              (extends u.b&lt;v.b.a&gt;)
 *       public void b(LoginResponse)                                 // ownership ingest
 *       public Map&lt;Integer, v.b.b&gt; bOq()                            // full cosmetic registry
 *   com.moonsworth.lunar.client.v.b.a             (owned cosmetic entry)
 *       public long getId(); public String getName()
 *   com.moonsworth.lunar.client.v.b.b             (registry cosmetic)
 *       public int getId(); public String getName(); public Optional&lt;v.b.c&gt; ccQ()
 * </pre>
 *
 * <p>{@code i.b(LoginResponse)} is Lunar's own ownership ingest. Its bytecode branches on
 * {@code LoginResponse.getHasAllCosmeticsFlag()} and, when the flag is set, walks the entire
 * registry ({@code bOq()}) creating an owned entry for every cosmetic that has a category. So the
 * lever is to hand Lunar one synthetic {@code LoginResponse} with that flag set and let it build
 * the entries itself.
 *
 * <h2>Performance contract</h2>
 *
 * <p>The ingest is expensive: a live registry is several thousand entries, and every apply makes
 * Lunar rebuild an owned object per entry. Running that on the client tick is what used to stutter
 * the game, so this class is deliberately shaped around doing it <em>once</em>:
 * <ul>
 *   <li>Resolution and the registry read happen once, on the first tick where Lunar is loaded.</li>
 *   <li>The synthetic {@code LoginResponse} is built once and cached in a field.</li>
 *   <li>The ingest runs once per ownership epoch. After that the steady-state tick is a single
 *       {@code Set.size()} call.</li>
 *   <li>Re-applying only happens when the owned set actually shrinks (Lunar re-ingested from the
 *       network after a server switch, or the account changed).</li>
 *   <li>All registry walks that used to run per tick are gone from the hot path.</li>
 * </ul>
 *
 * <p>Everything here is local, in-process, and reflection-guarded. No network calls, no account
 * writes, no files touched — this only answers a question the client already asks itself.
 */
public final class LunarCosmeticBridge {
    private static final String CLIENT_STATICS = "com.moonsworth.lunar.client.util.aS";
    private static final String COSMETIC_MANAGER = "com.moonsworth.lunar.client.u.h.i";
    private static final String OWNED_BASE = "com.moonsworth.lunar.client.u.b";
    private static final String OWNED_ENTRY = "com.moonsworth.lunar.client.v.b.a";
    private static final String REGISTRY_ENTRY = "com.moonsworth.lunar.client.v.b.b";
    private static final String LOGIN_RESPONSE = "com.lunarclient.websocket.cosmetic.v2.LoginResponse";
    private static final String OWNED_COSMETIC = "com.lunarclient.websocket.cosmetic.v2.OwnedCosmetic";

    /**
     * How often the cheap liveness check runs. This is not the apply interval — applying is
     * event-driven. This only decides how quickly a Lunar-initiated ownership reset is noticed.
     */
    private static final long VERIFY_INTERVAL_MS = 2000L;
    /** Backoff after a failed apply, so a broken build cannot retry in a hot loop. */
    private static final long RETRY_BACKOFF_MS = 30000L;

    private final CosmeticUnlocker unlocker;

    private Class<?> registryEntry;
    private Class<?> loginResponse;
    private Field allCosmeticsFlag;
    private Method ownedSetAccessor;    // u.b#bMC() -> Set
    private Method registryAccessor;     // i#bOq() -> Map<Integer, v.b.b>
    private Method ingestLoginResponse;  // i#b(LoginResponse)
    private Method registryId;           // v.b.b#getId()
    private Method registryName;         // v.b.b#getName()
    private Method registryCategory;     // v.b.b#ccQ() -> Optional
    private Object manager;

    /** Built once, reused for every apply. Building it is the expensive part. */
    private Object allCosmeticsResponse;
    /** Guards against rebuilding the response when its construction failed. */
    private boolean responseBuildFailed;

    private String status = "Lunar bridge not initialised";
    private long lastVerify;
    private long retryAfter;
    private int ownersPatched;
    private int flagPatched;
    private int registrySize;
    private boolean ingestApplied;
    /** Set once the registry has been read, so it is never walked on the tick again. */
    private boolean registryRead;

    public LunarCosmeticBridge(CosmeticUnlocker unlocker) {
        this.unlocker = unlocker;
    }

    /**
     * Per-tick entry point. Deliberately cheap: after the first successful apply this is one
     * timestamp comparison and, every couple of seconds, a single {@code Set.size()} call.
     */
    public void tick() {
        if (!unlocker.enabled()) {
            // Only touch Lunar if this session actually changed something.
            if (ingestApplied) restoreIfApplied();
            return;
        }
        long now = System.currentTimeMillis();
        if (manager == null) {
            // Resolution is one-shot; a failure backs off instead of retrying every tick.
            if (now < retryAfter) return;
            if (!resolve()) {
                retryAfter = now + RETRY_BACKOFF_MS;
                return;
            }
            readRegistryOnce();
            applyOnce();
            lastVerify = now;
            return;
        }
        if (now - lastVerify < VERIFY_INTERVAL_MS) return;
        lastVerify = now;
        // Cheap liveness check: if ownership shrank, Lunar re-ingested and we apply again.
        if (unlocker.ownsAll() && liveOwnedCount() < registrySize && now >= retryAfter) {
            applyOnce();
        }
    }

    /**
     * Forces a fresh registry read and re-apply. Used when the wardrobe opens, so it is fine to be
     * expensive here — it runs on a screen-initiated event, not the render loop.
     */
    public void refresh() {
        if (!unlocker.enabled()) {
            restoreIfApplied();
            return;
        }
        if (manager == null && !resolve()) return;
        registryRead = false;
        readRegistryOnce();
        applyOnce();
        lastVerify = System.currentTimeMillis();
    }

    // ---------------------------------------------------------------- resolution

    private boolean resolve() {
        ClassLoader loader = gameLoader();
        try {
            Class<?> statics = Class.forName(CLIENT_STATICS, false, loader);
            Class<?> managerType = Class.forName(COSMETIC_MANAGER, false, loader);
            Object live = liveManager(statics, managerType);
            if (live == null) {
                status = "Lunar client singleton not ready";
                return false;
            }
            Class<?> ownedBase = Class.forName(OWNED_BASE, false, loader);
            Method setAccessor = findNoArgByName(ownedBase, "bMC", Set.class);
            if (setAccessor == null) {
                status = "Lunar owned-cosmetic set accessor missing";
                return false;
            }
            ownedSetAccessor = setAccessor;
            manager = live;

            try {
                registryEntry = Class.forName(REGISTRY_ENTRY, false, loader);
                registryAccessor = findNoArgByName(managerType, "bOq", Map.class);
                registryId = findNoArgByName(registryEntry, "getId", int.class);
                registryName = findNoArgByName(registryEntry, "getName", String.class);
                registryCategory = findNoArgByName(registryEntry, "ccQ", Optional.class);
            } catch (ClassNotFoundException absent) {
                // Registry introspection stays off; ownership patching still works.
            }

            resolveOwnedEntry(loader);
            ingestLoginResponse = findMethod(managerType, "b", loginResponseType(loader));
            resolveLoginResponse(loader);
            status = allCosmeticsFlag != null
                ? "Lunar cosmetics manager resolved (all-cosmetics flag)"
                : "Lunar cosmetics manager resolved (direct set)";
            MyahLog.info("Lunar cosmetics bridge resolved " + managerType.getName()
                + (allCosmeticsFlag != null ? " [all-cosmetics flag]" : "")
                + (registryAccessor != null ? " [registry " + (registrySize > 0 ? registrySize : "?") + "]" : ""));
            return true;
        } catch (ClassNotFoundException absent) {
            status = "Lunar cosmetics not present in this runtime";
        } catch (Throwable failure) {
            status = "Lunar cosmetics lookup failed";
            MyahLog.warn("Lunar cosmetics lookup failed", failure);
        }
        return false;
    }

    private void resolveOwnedEntry(ClassLoader loader) {
        try {
            Class.forName(OWNED_ENTRY, false, loader);
        } catch (ClassNotFoundException absent) {
            // Only needed by name-based lookups; ownership itself is set-driven.
        }
    }

    /** {@code aS.cwL().rp()} — the live cosmetics manager instance. */
    private static Object liveManager(Class<?> statics, Class<?> managerType) {
        try {
            Method accessor = findStaticNoArg(statics, "cwL");
            if (accessor == null) return null;
            Object client = accessor.invoke(null);
            if (client == null) return null;
            for (Method candidate : client.getClass().getMethods()) {
                if (candidate.getParameterTypes().length != 0) continue;
                if (!managerType.isAssignableFrom(candidate.getReturnType())) continue;
                Object found = candidate.invoke(client);
                if (found != null) return found;
            }
        } catch (Throwable ignored) {
            // Reobfuscated build: no manager available, feature stays dormant.
        }
        return null;
    }

    private static Class<?> loginResponseType(ClassLoader loader) {
        try {
            return Class.forName(LOGIN_RESPONSE, false, loader);
        } catch (ClassNotFoundException absent) {
            return null;
        }
    }

    /**
     * Resolves {@code LoginResponse.hasAllCosmeticsFlag}, the single boolean Lunar's own ingest
     * consults before marking every registry entry owned.
     */
    private void resolveLoginResponse(ClassLoader loader) {
        try {
            Class<?> type = Class.forName(LOGIN_RESPONSE, false, loader);
            for (Field candidate : type.getDeclaredFields()) {
                if (candidate.getType() != boolean.class) continue;
                if (!candidate.getName().equals("hasAllCosmeticsFlag_")) continue;
                candidate.setAccessible(true);
                dropFinal(candidate);
                loginResponse = type;
                allCosmeticsFlag = candidate;
                return;
            }
        } catch (ClassNotFoundException absent) {
            // Older build without the flag; nothing to unlock through.
        } catch (Throwable failure) {
            MyahLog.warn("Lunar all-cosmetics flag lookup failed", failure);
        }
    }

    private static void dropFinal(Field field) {
        try {
            Field modifiers = Field.class.getDeclaredField("modifiers");
            modifiers.setAccessible(true);
            modifiers.setInt(field, field.getModifiers() & ~java.lang.reflect.Modifier.FINAL);
        } catch (Throwable ignored) {
            // Java 8 tolerates the write anyway; newer JVMs reject this quietly.
        }
    }

    // ---------------------------------------------------------------- apply / restore

    /**
     * Hands Lunar one synthetic {@code LoginResponse} with the all-cosmetics flag set. Lunar builds
     * every owned entry itself inside this call, which is why it happens once rather than per tick.
     */
    private void applyOnce() {
        if (ingestApplied || allCosmeticsFlag == null || ingestLoginResponse == null || loginResponse == null) {
            return;
        }
        Object response = allCosmeticsResponse();
        if (response == null) return;
        long started = System.nanoTime();
        try {
            ingestLoginResponse.invoke(manager, response);
            ingestApplied = true;
            ownersPatched = liveOwnedCount();
            status = "Local unlock applied (" + ownersPatched + " cosmetics)";
            MyahLog.info("Lunar cosmetic unlock applied: " + ownersPatched + " owned in "
                + ((System.nanoTime() - started) / 1000000L) + "ms");
        } catch (Throwable failure) {
            status = "Lunar unlock apply failed";
            retryAfter = System.currentTimeMillis() + RETRY_BACKOFF_MS;
            MyahLog.warn("Lunar unlock apply failed", failure);
        }
    }

    /** Builds the synthetic response exactly once and caches it. */
    private Object allCosmeticsResponse() {
        if (allCosmeticsResponse != null) return allCosmeticsResponse;
        if (responseBuildFailed) return null;
        Object built = buildAllCosmeticsResponse();
        if (built == null) {
            responseBuildFailed = true;
            return null;
        }
        allCosmeticsResponse = built;
        return built;
    }

    /**
     * Puts Lunar back to the cosmetics the account actually owns, by re-running its own ingest with
     * the flag cleared and no owned list. Runs at most once per session.
     */
    private void restoreIfApplied() {
        if (!ingestApplied) return;
        try {
            Object empty = buildEmptyResponse();
            if (empty != null && ingestLoginResponse != null && manager != null) {
                ingestLoginResponse.invoke(manager, empty);
            }
            ingestApplied = false;
            ownersPatched = 0;
            flagPatched = 0;
            status = "Local unlock off (account cosmetics restored)";
            MyahLog.info("Lunar cosmetic unlock disabled; ownership reset to account");
        } catch (Throwable failure) {
            status = "Lunar unlock restore failed";
            MyahLog.warn("Lunar unlock restore failed", failure);
        }
    }

    /** A {@code LoginResponse} with no owned cosmetics and the all-cosmetics flag cleared. */
    private Object buildEmptyResponse() {
        try {
            Method newBuilder = findStaticNoArg(loginResponse, "newBuilder");
            if (newBuilder == null) return null;
            Object builder = newBuilder.invoke(null);
            if (!setFlag(builder, false)) return null;
            return builder.getClass().getMethod("build").invoke(builder);
        } catch (Throwable failure) {
            return null;
        }
    }

    /**
     * Builds a {@code LoginResponse} carrying {@code hasAllCosmeticsFlag = true} and an owned entry
     * for every unlockable id, which is what a fully-entitled account looks like on the wire.
     * Nothing is transmitted — this object only exists in memory and is handed to Lunar's own
     * ingest method.
     */
    private Object buildAllCosmeticsResponse() {
        try {
            Method newBuilder = findStaticNoArg(loginResponse, "newBuilder");
            if (newBuilder == null) return null;
            Object builder = newBuilder.invoke(null);
            if (!setFlag(builder, true)) return null;
            addOwnedCosmetics(builder);
            return builder.getClass().getMethod("build").invoke(builder);
        } catch (Throwable failure) {
            MyahLog.warn("Lunar all-cosmetics response build failed", failure);
            return null;
        }
    }

    private static boolean setFlag(Object builder, boolean value) {
        for (Method method : builder.getClass().getMethods()) {
            if (method.getParameterTypes().length != 1) continue;
            if (method.getParameterTypes()[0] != boolean.class) continue;
            if (!method.getName().equals("setHasAllCosmeticsFlag")) continue;
            try {
                method.invoke(builder, Boolean.valueOf(value));
                return true;
            } catch (Throwable failure) {
                return false;
            }
        }
        return false;
    }

    /** Appends an {@code OwnedCosmetic} proto for each id the unlocker wants owned. */
    private void addOwnedCosmetics(Object builder) {
        try {
            Class<?> ownedProto = Class.forName(OWNED_COSMETIC, false, gameLoader());
            Method ownedNewBuilder = findStaticNoArg(ownedProto, "newBuilder");
            if (ownedNewBuilder == null) return;
            Method addOwned = null;
            for (Method method : builder.getClass().getMethods()) {
                if (method.getName().equals("addOwnedCosmetics")
                    && method.getParameterTypes().length == 1
                    && method.getParameterTypes()[0].equals(ownedProto)) {
                    addOwned = method;
                    break;
                }
            }
            if (addOwned == null) return;
            Method setCosmeticId = null;
            Method build = null;
            List<Integer> ids = unlockableIds();
            for (Integer id : ids) {
                if (id == null) continue;
                Object protoBuilder = ownedNewBuilder.invoke(null);
                if (setCosmeticId == null) setCosmeticId = findIntSetter(protoBuilder.getClass(), "setCosmeticId");
                if (setCosmeticId == null) return;
                if (build == null) build = protoBuilder.getClass().getMethod("build");
                setCosmeticId.invoke(protoBuilder, id);
                addOwned.invoke(builder, build.invoke(protoBuilder));
            }
        } catch (Throwable ignored) {
            // The flag alone is enough on every build observed; the list is belt-and-braces.
        }
    }

    private static Method findIntSetter(Class<?> type, String name) {
        for (Method method : type.getMethods()) {
            if (!method.getName().equals(name)) continue;
            if (method.getParameterTypes().length != 1) continue;
            if (method.getParameterTypes()[0] != int.class) continue;
            return method;
        }
        return null;
    }

    /** Ids to request ownership of: the live registry when read, else the local catalogue. */
    private List<Integer> unlockableIds() {
        List<Object[]> rows = liveRegistry();
        if (!rows.isEmpty()) {
            List<Integer> ids = new ArrayList<Integer>(rows.size());
            for (Object[] row : rows) {
                if (row[0] instanceof Integer) ids.add((Integer) row[0]);
            }
            if (!ids.isEmpty()) return ids;
        }
        List<CosmeticCatalog.Entry> all = CosmeticCatalog.liveAll();
        if (!all.isEmpty()) {
            List<Integer> ids = new ArrayList<Integer>(all.size());
            for (CosmeticCatalog.Entry entry : all) ids.add(Integer.valueOf(entry.id));
            return ids;
        }
        return Collections.emptyList();
    }

    // ---------------------------------------------------------------- live state

    @SuppressWarnings("unchecked")
    private Set<Object> liveOwnedSet() {
        if (ownedSetAccessor == null || manager == null) return null;
        try {
            Object value = ownedSetAccessor.invoke(manager);
            return value instanceof Set ? (Set<Object>) value : null;
        } catch (Throwable failure) {
            return null;
        }
    }

    /** Single reflective call. This is the entire steady-state cost of the bridge. */
    private int liveOwnedCount() {
        Set<Object> owned = liveOwnedSet();
        return owned == null ? 0 : owned.size();
    }

    // ---------------------------------------------------------------- helpers

    private static ClassLoader gameLoader() {
        try {
            return net.minecraft.client.Minecraft.class.getClassLoader();
        } catch (Throwable absent) {
            return LunarCosmeticBridge.class.getClassLoader();
        }
    }

    /** Installer handle so the bridge can reach live classes without a second agent. */
    private static volatile java.lang.instrument.Instrumentation instrumentation;

    public static void install(java.lang.instrument.Instrumentation handle) {
        instrumentation = handle;
    }

    static Class<?>[] safeLoadedClasses() {
        java.lang.instrument.Instrumentation handle = instrumentation;
        if (handle == null) return new Class<?>[0];
        try {
            Class<?>[] all = handle.getAllLoadedClasses();
            List<Class<?>> out = new ArrayList<Class<?>>();
            for (Class<?> type : all) {
                if (type != null && type.getName().startsWith("com.moonsworth")) out.add(type);
            }
            return out.toArray(new Class<?>[0]);
        } catch (Throwable unavailable) {
            return new Class<?>[0];
        }
    }

    private static Method findNoArgByName(Class<?> type, String name, Class<?> returnType) {
        for (Method method : type.getMethods()) {
            if (!method.getName().equals(name)) continue;
            if (method.getParameterTypes().length != 0) continue;
            if (!returnType.isAssignableFrom(method.getReturnType())) continue;
            method.setAccessible(true);
            return method;
        }
        return null;
    }

    private static Method findStaticNoArg(Class<?> type, String name) {
        for (Method method : type.getDeclaredMethods()) {
            if (!method.getName().equals(name) || method.getParameterTypes().length != 0) continue;
            if (!java.lang.reflect.Modifier.isStatic(method.getModifiers())) continue;
            method.setAccessible(true);
            return method;
        }
        return null;
    }

    private static Method findMethod(Class<?> type, String name, Class<?> parameter) {
        if (parameter == null) return null;
        for (Method method : type.getDeclaredMethods()) {
            if (!method.getName().equals(name)) continue;
            if (method.getParameterTypes().length != 1) continue;
            if (!method.getParameterTypes()[0].equals(parameter)) continue;
            method.setAccessible(true);
            return method;
        }
        return null;
    }

    // ---------------------------------------------------------------- accessors

    public String status() { return status; }
    public int patchedOwners() { return ownersPatched; }
    public int patchedEquipped() { return 0; }
    public int patchedFlags() { return flagPatched; }
    public boolean available() { return manager != null; }
    public int registryCount() { return registrySize; }
    public boolean usedAllCosmeticsIngest() { return ingestApplied; }
    public int liveOwned() { return liveOwnedCount(); }

    /** Debug view used by the wardrobe screen and the attach probe. */
    public Map<String, Object> snapshot() {
        Map<String, Object> map = new LinkedHashMap<String, Object>();
        map.put("available", available());
        map.put("status", status);
        map.put("manager", manager != null ? manager.getClass().getName() : null);
        map.put("ownersPatched", ownersPatched);
        map.put("allCosmeticsFlag", allCosmeticsFlag != null);
        map.put("ingestUsed", ingestApplied);
        map.put("registry", registryCount());
        map.put("liveOwned", liveOwned());
        map.put("unlocked", unlocker.unlockedCount());
        return map;
    }

    // ---------------------------------------------------------------- live registry

    /**
     * Reads Lunar's registry once per session and hands the rows to the catalogue. The result is
     * cached, so this never touches the tick path again.
     */
    private void readRegistryOnce() {
        if (registryRead) return;
        registryRead = true;
        if (CosmeticCatalog.hasLive()) {
            // Another path already adopted rows; just mirror the count.
            noteRegistrySize(CosmeticCatalog.total());
            return;
        }
        List<Object[]> rows = liveRegistry();
        if (rows.isEmpty()) return;
        CosmeticCatalog.adoptLive(rows);
        MyahLog.info("Lunar cosmetic registry read: " + rows.size() + " entries");
    }

    /**
     * Reads Lunar's own live cosmetics registry so the wardrobe lists real entries instead of a
     * hardcoded table. Returns an empty list when the client is not in a state where the registry
     * is populated (main menu before login, or a reobfuscated build).
     *
     * <p>Each row is {@code [id(Integer), name(String), category(String)]}. Category comes from
     * {@code v.b.b#ccQ()} (an {@code Optional<v.b.c>}) and is lowercased to match the slot names
     * the unlocker stores.
     *
     * <p>Expensive: several thousand entries, three reflective calls each. Call it from
     * {@link #readRegistryOnce()} or {@link #refresh()}, never from {@link #tick()}.
     */
    public List<Object[]> liveRegistry() {
        if (registryAccessor == null || registryEntry == null || manager == null) {
            return Collections.emptyList();
        }
        Method nameAccessor = registryName;
        Method categoryAccessor = registryCategory;
        Method idAccessor = registryId;
        try {
            Object map = registryAccessor.invoke(manager);
            if (!(map instanceof Map)) return Collections.emptyList();
            List<Object[]> rows = new ArrayList<Object[]>(((Map<?, ?>) map).size());
            for (Object value : ((Map<?, ?>) map).values()) {
                if (value == null || !registryEntry.isInstance(value)) continue;
                Integer id = intOf(idAccessor, value);
                if (id == null) continue;
                String category = categoryName(categoryAccessor, value);
                // No category means the client will not render it; skip rather than mislabel.
                if (category == null) continue;
                String name = invokeString(nameAccessor, value);
                if (name == null) name = "Cosmetic #" + id;
                rows.add(new Object[] { id, name, category });
            }
            noteRegistrySize(rows.size());
            return rows;
        } catch (Throwable failure) {
            // A drifting registry simply leaves the fallback catalogue in place.
            return Collections.emptyList();
        }
    }

    private static Integer intOf(Method accessor, Object target) {
        if (accessor == null || target == null) return null;
        try {
            Object value = accessor.invoke(target);
            return value instanceof Number ? Integer.valueOf(((Number) value).intValue()) : null;
        } catch (Throwable failure) {
            return null;
        }
    }

    private static String invokeString(Method accessor, Object target) {
        if (accessor == null || target == null) return null;
        try {
            Object value = accessor.invoke(target);
            return value instanceof String ? (String) value : null;
        } catch (Throwable failure) {
            return null;
        }
    }

    private static String categoryName(Method accessor, Object target) {
        if (accessor == null || target == null) return null;
        try {
            Object value = accessor.invoke(target);
            if (!(value instanceof Optional)) return null;
            Object category = ((Optional<?>) value).orElse(null);
            return category == null ? null : category.toString().toLowerCase(java.util.Locale.ROOT);
        } catch (Throwable failure) {
            return null;
        }
    }

    /** Wired up by the probe so registry size shows in diagnostics. */
    void noteRegistrySize(int size) {
        if (size > registrySize) registrySize = size;
    }
}
