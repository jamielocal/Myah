package dev.myah.ui;

import dev.myah.core.MyahCore;
import dev.myah.chat.EasterEgg;
import dev.myah.chat.MyahChat;
import dev.myah.command.CommandCmdLog;
import dev.myah.chat.ChatComponentUtil;
import dev.myah.config.MyahConfig;
import dev.myah.bedwars.BedWarsGameState;
import dev.myah.bedwars.CompassInventoryService;
import dev.myah.render.RenderPrimitives;
import dev.myah.render.ScreenBlur;
import dev.myah.render.hud.DebugHudRenderer;
import dev.myah.render.hud.HeightLimitRenderer;
import dev.myah.render.hud.NotificationRenderer;
import dev.myah.render.hud.StatsOverlayRenderer;
import dev.myah.render.hud.FreeCompassRenderer;
import dev.myah.ui.screen.AccountsScreen;
import dev.myah.ui.screen.UserSetupScreen;
import dev.myah.ui.clickgui.input.InputBinding;
import java.util.function.Predicate;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiMultiplayer;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.inventory.ContainerChest;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.init.Items;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.client.event.EntityViewRenderEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import org.lwjgl.input.Mouse;

public final class ClientEvents {
    private static final class FadedTeammateState {
        final net.minecraft.scoreboard.Scoreboard scoreboard;
        final net.minecraft.scoreboard.ScorePlayerTeam localTeam;
        final net.minecraft.scoreboard.ScorePlayerTeam originalTeam;
        final boolean previousFriendlyVisibility;
        final boolean reassignedTeam;

        FadedTeammateState(net.minecraft.scoreboard.Scoreboard scoreboard,
                           net.minecraft.scoreboard.ScorePlayerTeam localTeam,
                           net.minecraft.scoreboard.ScorePlayerTeam originalTeam,
                           boolean previousFriendlyVisibility, boolean reassignedTeam) {
            this.scoreboard = scoreboard;
            this.localTeam = localTeam;
            this.originalTeam = originalTeam;
            this.previousFriendlyVisibility = previousFriendlyVisibility;
            this.reassignedTeam = reassignedTeam;
        }
    }

    private static final int ACCOUNTS_BUTTON_ID = 76124;
    private static final String LUNAR_MENU_ADDER = "com.moonsworth.lunar.c.f.b.e";
    private GuiScreen lastMenuScreen;
    /** lunar's main menu screen package: com.moonsworth.lunar.legacy.wrapper.d.b.f */
    private static final String LUNAR_MAIN_MENU_PREFIX = "com.moonsworth.lunar.";
    private static net.minecraft.client.gui.GuiScreen pendingScreen;
    private static boolean cryptoPromptShown;
    private final StatsOverlayRenderer overlay = new StatsOverlayRenderer(MyahCore.get().config().get(), MyahCore.get().players(), MyahCore.get().displayOverrides(), MyahCore.get().fonts());
    private final NotificationRenderer notifications = new NotificationRenderer(MyahCore.get().notifications(), MyahCore.get().fonts());
    private final DebugHudRenderer debug = new DebugHudRenderer(MyahCore.get().fonts());
    private final HeightLimitRenderer heightLimit = new HeightLimitRenderer(MyahCore.get().config().get(), MyahCore.get().fonts());
    private final FreeCompassRenderer freeCompass = new FreeCompassRenderer(MyahCore.get().config().get(), MyahCore.get().fonts());
    private final dev.myah.render.hud.SessionStatsRenderer sessionStats = new dev.myah.render.hud.SessionStatsRenderer(
        MyahCore.get().config().get(), MyahCore.get().sessionStats(), MyahCore.get().fonts());
    private final dev.myah.render.hud.ResourceCountRenderer resourceCount = new dev.myah.render.hud.ResourceCountRenderer(
        MyahCore.get().config().get(), MyahCore.get().fonts());
    private final dev.myah.render.hud.StatusEffectsRenderer statusEffects = new dev.myah.render.hud.StatusEffectsRenderer(
        MyahCore.get().config().get(), MyahCore.get().fonts());
    private final dev.myah.render.hud.MediaDisplayRenderer mediaDisplay = new dev.myah.render.hud.MediaDisplayRenderer(
        MyahCore.get().config().get(), MyahCore.get().music(), MyahCore.get().fonts());
    private final CompassInventoryService compassInventory = new CompassInventoryService(MyahCore.get().config().get(), MyahCore.get().games());
    private final dev.myah.render.hud.BedTrackerRenderer bedTracker = new dev.myah.render.hud.BedTrackerRenderer(
        MyahCore.get().config().get(), MyahCore.get().bedTracker(), MyahCore.get().fonts());
    private final dev.myah.alert.EquipmentGameCheck equipmentGame = MyahCore.get().equipmentGame();
    private final dev.myah.render.VisualEffects visualEffects = new dev.myah.render.VisualEffects(MyahCore.get().config().get());
    private final dev.myah.core.PacketTestService packetTest = new dev.myah.core.PacketTestService();
    private boolean setupQueued;
    private boolean guiKeyWasDown;
    private long lastAccountStatusCheck = System.currentTimeMillis();
    private final java.util.Map<net.minecraft.entity.player.EntityPlayer, FadedTeammateState> fadedTeammates =
        new java.util.IdentityHashMap<net.minecraft.entity.player.EntityPlayer, FadedTeammateState>();

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onAnticheatPreTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.START) MyahCore.get().observerChecks().preTick(Minecraft.getMinecraft());
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        restoreFadedTeammates();
        Minecraft minecraft = Minecraft.getMinecraft();
        // Deliver at most one queued local chat message, and only while Grim would not read the
        // client as moving (see LocalChatQueue for the ChatC state it waits on).
        dev.myah.chat.LocalChatQueue.tick(minecraft);
        if (pendingScreen != null) {
            minecraft.displayGuiScreen(pendingScreen);
            pendingScreen = null;
        }
        replaceVanillaChat(minecraft);
        MyahCore core = MyahCore.get();
        packetTest.tick(minecraft);
        core.connectionAlerts().tick();
        core.music().tick();
        dev.myah.render.tab.StatsTabOverlay.install(minecraft, core.config().get(), core.players());
        core.displayFaker().tick();
        core.freelook().tick();
        core.hitReg().tick();
        core.games().tick();
        core.splitReminder().tick(minecraft, core.games().getState());
        equipmentGame.tick(minecraft, core.games());
        core.bedTracker().tick(minecraft, equipmentGame, core.config().get().bedDistance);
        core.hackerAlerts().updateGame(minecraft.theWorld, core.games().getState());
        core.snipeAlerts().updateGame(minecraft.theWorld, core.games().getState());
        core.worldChanger().tick(minecraft);
        core.alertParty().tick(minecraft, equipmentGame);
        core.anticheatMemory().tick(minecraft, core.games().getState());
        core.aim().tick(minecraft);
        core.playerChecks().tick(minecraft);
        core.itemAlerts().tick(minecraft, equipmentGame);
        core.armorAlerts().tick(minecraft, equipmentGame);
        compassInventory.tick();
        syncOverlayPlayerSource(core);
        core.players().tick();
        core.snipeAlerts().observeGear(minecraft, equipmentGame);
        core.snipeAlerts().tick(new java.util.ArrayList<dev.myah.player.TrackedPlayer>(core.players().snapshot()));
        if (minecraft.theWorld != null) for (Object value : minecraft.theWorld.playerEntities) {
            if (value instanceof net.minecraft.entity.player.EntityPlayer && value != minecraft.thePlayer) core.anticheat().observe((net.minecraft.entity.player.EntityPlayer) value);
        }
        core.users().tick(core.players().snapshot());
        core.cosmetics().tick();
        core.discord().tick(core.games().getState(),
            minecraft.getCurrentServerData() == null ? "" : minecraft.getCurrentServerData().serverIP,
            minecraft.getSession() == null ? "" : minecraft.getSession().getUsername());
        boolean guiDown = InputBinding.isDown(core.config().get().clickGuiKey);
        if (guiDown && !guiKeyWasDown && minecraft.currentScreen == null) dev.myah.ui.screen.ClickGuiScreens.open();
        guiKeyWasDown = guiDown;
        if (!cryptoPromptShown && minecraft.currentScreen instanceof GuiMainMenu
            && !dev.myah.api.network.CryptoPolicy.initialize()) {
            cryptoPromptShown = true;
            minecraft.displayGuiScreen(new dev.myah.ui.screen.JavaRuntimePrompt(minecraft.currentScreen));
            return;
        }
        if (!setupQueued && minecraft.currentScreen instanceof GuiMainMenu && core.users().needsSetup()) {
            setupQueued = true;
            minecraft.displayGuiScreen(new UserSetupScreen(minecraft.currentScreen));
        }
        if ((minecraft.currentScreen instanceof GuiMainMenu || minecraft.currentScreen instanceof AccountsScreen)
            && core.accountStatus().isAvailable() && System.currentTimeMillis() - lastAccountStatusCheck >= 600000L) {
            lastAccountStatusCheck = System.currentTimeMillis();
            core.accountStatus().checkCurrent();
        }
    }

    @SubscribeEvent
    public void fadeNearbyTeammate(net.minecraftforge.client.event.RenderPlayerEvent.Pre event) {
        MyahCore core = MyahCore.get();
        Minecraft minecraft = Minecraft.getMinecraft();
        MyahConfig.Teams config = core.config().get().teams;
        net.minecraft.entity.player.EntityPlayer player = event.entityPlayer;
        if (player == null || fadedTeammates.containsKey(player) || !config.enabled || !config.fadeCloseTeammates
            || !equipmentGame.isAllowed() || minecraft.theWorld == null || player == minecraft.thePlayer
            || minecraft.thePlayer == null || player.isInvisible()
            || player.getDistanceSqToEntity(minecraft.thePlayer) > 4D
            || !core.teams().isTeammate(player)) return;
        if (!(minecraft.thePlayer.getTeam() instanceof net.minecraft.scoreboard.ScorePlayerTeam)) return;
        net.minecraft.scoreboard.Scoreboard scoreboard = minecraft.theWorld.getScoreboard();
        net.minecraft.scoreboard.ScorePlayerTeam localTeam = (net.minecraft.scoreboard.ScorePlayerTeam) minecraft.thePlayer.getTeam();
        net.minecraft.scoreboard.ScorePlayerTeam originalTeam = player.getTeam() instanceof net.minecraft.scoreboard.ScorePlayerTeam
            ? (net.minecraft.scoreboard.ScorePlayerTeam) player.getTeam() : null;
        boolean reassignedTeam = originalTeam != localTeam;
        if (reassignedTeam) {
            scoreboard.removePlayerFromTeams(player.getName());
            if (!scoreboard.addPlayerToTeam(player.getName(), localTeam.getRegisteredName())) {
                if (originalTeam != null) scoreboard.addPlayerToTeam(player.getName(), originalTeam.getRegisteredName());
                return;
            }
        }
        fadedTeammates.put(player, new FadedTeammateState(scoreboard, localTeam, originalTeam,
            localTeam.getSeeFriendlyInvisiblesEnabled(), reassignedTeam));
        localTeam.setSeeFriendlyInvisiblesEnabled(true);
        player.setInvisible(true);
    }

    @SubscribeEvent
    public void restoreNearbyTeammate(net.minecraftforge.client.event.RenderPlayerEvent.Post event) {
        restoreFadedTeammate(event.entityPlayer);
    }

    private void restoreFadedTeammates() {
        for (net.minecraft.entity.player.EntityPlayer player : new java.util.ArrayList<net.minecraft.entity.player.EntityPlayer>(fadedTeammates.keySet())) {
            restoreFadedTeammate(player);
        }
    }

    private void restoreFadedTeammate(net.minecraft.entity.player.EntityPlayer player) {
        FadedTeammateState state = fadedTeammates.remove(player);
        if (state == null) return;
        player.setInvisible(false);
        state.localTeam.setSeeFriendlyInvisiblesEnabled(state.previousFriendlyVisibility);
        if (state.reassignedTeam) {
            state.scoreboard.removePlayerFromTeams(player.getName());
            if (state.originalTeam != null) state.scoreboard.addPlayerToTeam(player.getName(), state.originalTeam.getRegisteredName());
        }
    }

    /** Defers command-opened screens until after Minecraft closes the chat box. */
    public static void openAfterChat(net.minecraft.client.gui.GuiScreen screen) { pendingScreen = screen; }

    private static void syncOverlayPlayerSource(MyahCore core) {
        boolean inGame = core.games().getState() == BedWarsGameState.IN_GAME;
        boolean enabled = core.config().get().overlay.enabled;
        boolean snipeAlert = core.config().get().snipeAlert.enabled;
        String detection = core.config().get().overlay.playerDetection;
        boolean who = inGame && (snipeAlert || enabled && MyahConfig.OVERLAY_DETECTION_WHO.equals(detection));
        boolean genericDiscovery = enabled
            && inGame && MyahConfig.OVERLAY_DETECTION_GEN_DISCOVERY.equals(detection);
        core.players().setIncludeSelf(enabled && inGame && core.config().get().overlay.includeSelf);
        if (who && !core.players().isGameRosterActive()) core.players().beginGameRoster();
        else if (!who && core.players().isGameRosterActive()) core.players().endGameRoster();
        core.players().setGenericDiscoveryActive(genericDiscovery);
    }

    @SubscribeEvent
    public void onServerConnected(FMLNetworkEvent.ClientConnectedToServerEvent event) {
        MyahCore.get().preventCrash().attach(event.manager);
        MyahCore.get().connectionAlerts().onConnected();
        MyahCore.get().users().onServerConnected();
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onCompassPicker(net.minecraftforge.client.event.MouseEvent event) {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (!event.buttonstate || minecraft.currentScreen != null || minecraft.thePlayer == null || minecraft.theWorld == null
            || !MyahCore.get().config().get().utilities.freeCompass) return;
        int useItem = minecraft.gameSettings.keyBindUseItem.getKeyCode();
        ItemStack held = minecraft.thePlayer.getHeldItem();
        if (event.button != useItem + 100 || held == null || held.getItem() != Items.compass) return;
        event.setCanceled(true);
        minecraft.displayGuiScreen(new dev.myah.ui.screen.CompassTargetScreen(null));
    }

    @SubscribeEvent
    public void onCommandLogNpcClick(net.minecraftforge.client.event.MouseEvent event) {
        if (!CommandCmdLog.isEnabled() || !event.buttonstate || Minecraft.getMinecraft().currentScreen != null
            || event.button != Minecraft.getMinecraft().gameSettings.keyBindUseItem.getKeyCode() + 100) return;
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft.thePlayer == null || minecraft.pointedEntity == null) return;
        String name = minecraft.pointedEntity.getDisplayName() == null
            ? minecraft.pointedEntity.getName() : minecraft.pointedEntity.getDisplayName().getUnformattedText();
        MyahChat.info("NPC/entity click: " + name + " (entity " + minecraft.pointedEntity.getEntityId() + ").");
    }

    @SubscribeEvent
    public void onCommandLogMenuClick(GuiScreenEvent.MouseInputEvent.Pre event) {
        if (!CommandCmdLog.isEnabled() || !(event.gui instanceof GuiContainer)
            || Mouse.getEventButton() < 0 || !Mouse.getEventButtonState()) return;
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft.thePlayer == null || minecraft.thePlayer.openContainer == null) return;
        Slot slot;
        try {
            slot = ReflectionHelper.getPrivateValue(GuiContainer.class, (GuiContainer) event.gui,
                "theSlot", "field_147006_u");
        } catch (RuntimeException ignored) { return; }
        if (slot == null || slot.getStack() == null) return;
        ItemStack item = slot.getStack();
        String inventory = slot.inventory == null ? "menu" : slot.inventory.getName();
        MyahChat.info("Menu click: " + item.getDisplayName() + " in " + inventory + " (slot " + slot.slotNumber + ").");
    }

    @SubscribeEvent
    public void onServerDisconnected(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        compassInventory.reset();
        visualEffects.reset();
        Minecraft.getMinecraft().addScheduledTask(() -> {
            equipmentGame.reset();
            MyahCore.get().bedTracker().reset();
            MyahCore.get().teams().reset();
            MyahCore.get().itemAlerts().reset();
            MyahCore.get().armorAlerts().reset();
            MyahCore.get().alertParty().reset();
            MyahCore.get().anticheatMemory().resetQueue();
            MyahCore.get().worldChanger().reset();
            MyahCore.get().aim().clear();
            MyahCore.get().playerChecks().clear();
            MyahCore.get().observerChecks().clear();
        });
        MyahCore.get().sessionStats().disconnected();
        MyahCore.get().preventCrash().detach();
        MyahCore.get().connectionAlerts().onDisconnected();
        MyahCore.get().users().onServerDisconnected();
        MyahCore.get().displayFaker().reset();
        MyahCore.get().freelook().reset();
        MyahCore.get().hitReg().reset();
        MyahCore.get().displayOverrides().clear();
        MyahCore.get().players().reset();
        MyahCore.get().anticheat().clear();
        MyahCore.get().fastMine().clear();
        MyahCore.get().discord().clear();
        MyahCore.get().partyUtils().reset();
    }

    @SubscribeEvent
    public void onObsidianPlacement(PlayerInteractEvent event) {
        if (event.action != PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK) return;
        Minecraft minecraft = Minecraft.getMinecraft();
        MyahCore core = MyahCore.get();
        if (event.entityPlayer != minecraft.thePlayer || !core.config().get().utilities.antiMisplace
            || core.games().getState() != BedWarsGameState.IN_GAME || event.face == null) return;
        ItemStack held = event.entityPlayer.getHeldItem();
        if (held == null || held.getItem() != Item.getItemFromBlock(Blocks.obsidian)) return;
        BlockPos target = event.pos.offset(event.face);
        if (!isAdjacentToBed(target, position -> event.entityPlayer.worldObj.getBlockState(position).getBlock() == Blocks.bed)) {
            event.setCanceled(true);
        }
    }

    static boolean isAdjacentToBed(BlockPos target, Predicate<BlockPos> bedAt) {
        for (EnumFacing facing : EnumFacing.values()) if (bedAt.test(target.offset(facing))) return true;
        return false;
    }

    @SubscribeEvent
    public void onShopPurchase(GuiScreenEvent.MouseInputEvent.Pre event) {
        MyahCore core = MyahCore.get();
        if (!core.config().get().utilities.antiMultiPurchase || !(event.gui instanceof GuiContainer)
            || org.lwjgl.input.Mouse.getEventButton() != 0 || !org.lwjgl.input.Mouse.getEventButtonState()
            || org.lwjgl.input.Keyboard.isKeyDown(org.lwjgl.input.Keyboard.KEY_LSHIFT)
            || org.lwjgl.input.Keyboard.isKeyDown(org.lwjgl.input.Keyboard.KEY_RSHIFT)) return;
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft.thePlayer == null || !(minecraft.thePlayer.openContainer instanceof ContainerChest)) return;
        ContainerChest container = (ContainerChest) minecraft.thePlayer.openContainer;
        IInventory shop = container.getLowerChestInventory();
        if (isStorageInventory(shop)) return;
        int slot = chestSlotAt((GuiContainer) event.gui, shop.getSizeInventory() / 9, mouseX(minecraft), mouseY(minecraft));
        if (slot < 0 || slot >= shop.getSizeInventory()) return;
        ItemStack item = shop.getStackInSlot(slot);
        if (hasDuplicate(item, minecraft.thePlayer.inventory.mainInventory)
            || hasDuplicate(item, minecraft.thePlayer.inventory.armorInventory)) event.setCanceled(true);
    }

    /** Real chests and ender chests hold storage, so taking a second copy from them is never a purchase. */
    static boolean isStorageInventory(IInventory inventory) {
        if (inventory == null) return false;
        String display = inventory.getDisplayName() == null ? "" : inventory.getDisplayName().getUnformattedText();
        return isStorageTitle(inventory.getName(), display);
    }

    static boolean isStorageTitle(String name, String display) {
        for (String value : new String[] { name, display }) {
            if (value == null) continue;
            String title = net.minecraft.util.EnumChatFormatting.getTextWithoutFormattingCodes(value).trim().toLowerCase(java.util.Locale.ROOT);
            if (title.equals("chest") || title.equals("large chest") || title.equals("ender chest")
                || title.equals("container.chest") || title.equals("container.chestdouble")
                || title.equals("container.enderchest")) return true;
        }
        return false;
    }

    static int chestSlotAt(GuiContainer gui, int rows, int x, int y) {
        int left = (gui.width - 176) / 2;
        int top = (gui.height - (114 + rows * 18)) / 2;
        int slotX = x - left - 8;
        int slotY = y - top - 18;
        if (slotX < 0 || slotY < 0 || slotX >= 162 || slotY >= rows * 18
            || slotX % 18 >= 16 || slotY % 18 >= 16) return -1;
        return slotY / 18 * 9 + slotX / 18;
    }

    static boolean hasDuplicate(ItemStack purchase, ItemStack[] inventory) {
        if (!isProtectedPurchase(purchase) || inventory == null) return false;
        for (ItemStack owned : inventory) if (samePurchase(purchase, owned)) return true;
        return false;
    }

    static boolean isProtectedPurchase(ItemStack item) {
        if (item == null || isConsumablePurchase(item.getItem())) return false;
        return item.getMaxStackSize() == 1
            || item.getItem() == Items.stick && item.getDisplayName().toLowerCase(java.util.Locale.ROOT).contains("knockback");
    }

    /** Potions and water buckets are used up, so buying several in a row is normal. */
    static boolean isConsumablePurchase(net.minecraft.item.Item item) {
        return item == Items.potionitem || item == Items.water_bucket;
    }

    static boolean samePurchase(ItemStack first, ItemStack second) {
        return first != null && second != null && first.getItem() == second.getItem()
            && first.getDisplayName().equals(second.getDisplayName());
    }

    private static int mouseX(Minecraft minecraft) {
        ScaledResolution resolution = new ScaledResolution(minecraft);
        return org.lwjgl.input.Mouse.getEventX() * resolution.getScaledWidth() / minecraft.displayWidth;
    }

    private static int mouseY(Minecraft minecraft) {
        ScaledResolution resolution = new ScaledResolution(minecraft);
        return resolution.getScaledHeight() - org.lwjgl.input.Mouse.getEventY() * resolution.getScaledHeight() / minecraft.displayHeight - 1;
    }

    @SubscribeEvent
    public void onDebugText(RenderGameOverlayEvent.Text event) {
        MyahConfig config = MyahCore.get().config().get();
        if (!config.utilities.fpsSpoofer) return;
        for (int index = 0; index < event.left.size(); index++) {
            event.left.set(index, dev.myah.core.FpsSpoofer.debugLine(event.left.get(index), config));
        }
    }

    @SubscribeEvent
    public void onOverlayStart(RenderGameOverlayEvent.Pre event) {
        if (event.type != RenderGameOverlayEvent.ElementType.ALL) return;
        MyahCore core = MyahCore.get();
        core.displayFaker().rewriteScoreboard(core.games().getState());
        visualEffects.render();
        ScreenBlur.capture();
    }

    /**
     * Lunar replaces the vanilla main menu with its own legacy wrapper screen,
     * so an instanceof check against GuiMainMenu alone never matches there.
     */
    private static boolean isMainMenu(GuiScreen screen) {
        if (screen instanceof GuiMainMenu) return true;
        return screen != null && screen.getClass().getName().startsWith(LUNAR_MAIN_MENU_PREFIX);
    }

    @SubscribeEvent
    public void onMainMenuInit(GuiScreenEvent.InitGuiEvent.Post event) {
        if (!isMainMenu(event.gui)) return;
        GuiButton singleplayer = null;
        for (GuiButton button : event.buttonList) {
            if (button.id == 1) { singleplayer = button; break; }
        }
        if (singleplayer == null) return;
        singleplayer.width = 98;
        event.buttonList.add(new GuiButton(ACCOUNTS_BUTTON_ID, singleplayer.xPosition + 102, singleplayer.yPosition, 98, singleplayer.height, "Accounts"));
        // "Accounts Manager" is Lunar-only; it is added by installLunarMenuButtons through Lunar's own menu.
    }

    @SubscribeEvent
    public void onMainMenuAction(GuiScreenEvent.ActionPerformedEvent.Pre event) {
        if (!isMainMenu(event.gui)) return;
        if (event.button.id == ACCOUNTS_BUTTON_ID) {
            event.setCanceled(true);
            Minecraft.getMinecraft().displayGuiScreen(new AccountsScreen(event.gui));
        }
    }

    @SubscribeEvent
    public void onMultiplayerInit(GuiScreenEvent.InitGuiEvent.Post event) {
        if (!(event.gui instanceof GuiMultiplayer)) return;
        // Top-right corner: the bottom rows are full, and the server list starts below y=32.
        boolean present = false;
        for (GuiButton button : event.buttonList) present |= button.id == AccountsShortcutButton.ID;
        if (!present) event.buttonList.add(new AccountsShortcutButton(event.gui, event.gui.width - 105, 5, 100, 20));
        try {
            ServerList servers = ReflectionHelper.getPrivateValue(GuiMultiplayer.class, (GuiMultiplayer) event.gui,
                "savedServerList", "field_146804_i");
            if (servers == null) return;
            boolean changed = false;
            for (int index = servers.countServers() - 1; index >= 0; index--) {
                ServerData server = servers.getServerData(index);
                if (server == null || !AddressValidator.valid(server.serverIP)) {
                    servers.removeServerData(index);
                    changed = true;
                }
            }
            if (changed) servers.saveServerList();
        } catch (Throwable ignored) {
            // Multiplayer remains vanilla if a Forge mapping or server-list shape changes.
        }
    }

    @SubscribeEvent
    public void onOverlay(RenderGameOverlayEvent.Post event) {
        if (event.type != RenderGameOverlayEvent.ElementType.ALL) return;
        try {
            RenderPrimitives.restoreHudState();
            if (!(Minecraft.getMinecraft().currentScreen instanceof dev.myah.ui.screen.HudEditorScreen)) {
                overlay.render(); sessionStats.render(); resourceCount.render(); bedTracker.render(); mediaDisplay.render(); statusEffects.render();
            }
            heightLimit.render(); freeCompass.render(); debug.render();
            if (Minecraft.getMinecraft().currentScreen == null) notifications.render();
        } finally {
            MyahCore.get().displayFaker().restoreScoreboard();
            RenderPrimitives.restoreHudState();
        }
    }

    /**
     * Lunar never fires GuiScreenEvent.InitGuiEvent for its own menu screen, so the
     * buttons have to be installed from a frame hook. This runs every frame, so it
     * exits on a memoized screen identity check before doing any work.
     */
    @SubscribeEvent
    public void onMainMenuFrame(net.minecraftforge.client.event.GuiScreenEvent.DrawScreenEvent.Post event) {
        GuiScreen screen = event.gui;
        if (screen == lastMenuScreen) return;
        lastMenuScreen = screen;
        installLunarMenuButtons(screen);
    }

    /**
     * Lunar clears and rebuilds its own widget list on every layout pass, so anything
     * appended to GuiScreen.buttonList or to Lunar il is discarded on the next rebuild.
     * The durable hook is Lunar own adder, which registers the widget with the menu.
     */
    private void installLunarMenuButtons(GuiScreen screen) {
        if (screen == null || !isMainMenu(screen)) return;
        Object menu = screen;
        try {
            Class<?> adder = Class.forName(LUNAR_MENU_ADDER, false, screen.getClass().getClassLoader());
            java.lang.reflect.Method add = null;
            for (java.lang.reflect.Method method : adder.getMethods()) {
                if (!method.getName().equals("b")) continue;
                if (method.getParameterTypes().length != 1) continue;
                add = method;
                break;
            }
            if (add == null) {
                dev.myah.debug.MyahLog.warn("Myah menu inject: no adder on " + adder.getName());
                return;
            }
            Object widget = buildAccountsWidget(screen, add.getParameterTypes()[0]);
            if (widget == null) {
                dev.myah.debug.MyahLog.warn("Myah menu inject: no widget ctor on " + add.getParameterTypes()[0].getName());
                return;
            }
            add.invoke(menu, widget);
            dev.myah.debug.MyahLog.info("Myah menu inject: added via " + adder.getName() + "#b");
        } catch (Throwable failure) {
            dev.myah.debug.MyahLog.warn("Myah menu inject failed: " + failure);
        }
    }

    private static Object buildAccountsWidget(GuiScreen screen, Class<?> widgetType) {
        for (java.lang.reflect.Constructor<?> constructor : widgetType.getConstructors()) {
            Class<?>[] types = constructor.getParameterTypes();
            if (types.length != 7) continue;
            if (!GuiScreen.class.isAssignableFrom(types[0])) continue;
            if (types[1] != int.class || types[2] != int.class || types[3] != int.class || types[4] != int.class) continue;
            if (types[5] != String.class || !Runnable.class.isAssignableFrom(types[6])) continue;
            int x = screen.width / 2 - 100;
            int y = screen.height / 4 + 48 + 24 + 24;
            Runnable open = new Runnable() {
                @Override
                public void run() {
                    Minecraft.getMinecraft().displayGuiScreen(new AccountsScreen(Minecraft.getMinecraft().currentScreen));
                }
            };
            try {
                return constructor.newInstance(screen, x, y, 200, 20, "Accounts Manager", open);
            } catch (Throwable ignored) {
                return null;
            }
        }
        return null;
    }

    @SubscribeEvent
    public void onNotificationsMenu(net.minecraftforge.client.event.GuiScreenEvent.DrawScreenEvent.Post event) {
        if (!(event.gui instanceof dev.myah.ui.screen.HudEditorScreen)) {
            try { if (Minecraft.getMinecraft().theWorld != null) notifications.render(); }
            finally { RenderPrimitives.restoreHudState(); }
        }
    }

    @SubscribeEvent
    public void onMilkFinished(net.minecraftforge.event.entity.player.PlayerUseItemEvent.Finish event) {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (event.entityPlayer != minecraft.thePlayer || !equipmentGame.isAllowed() || event.item == null) return;
        net.minecraft.util.ResourceLocation id = Item.itemRegistry.getNameForObject(event.item.getItem());
        String name = net.minecraft.util.EnumChatFormatting.getTextWithoutFormattingCodes(event.item.getDisplayName());
        if (id != null && "minecraft:milk_bucket".equals(id.toString()) && name.toLowerCase(java.util.Locale.ROOT).contains("milk")) {
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onRenderHand(RenderHandEvent event) {
        visualEffects.captureHand(event);
        if (!dev.myah.core.ViewModelHook.isInstalled()) dev.myah.core.ViewModelHook.apply();
    }

    @SubscribeEvent
    public void onCameraSetup(EntityViewRenderEvent.CameraSetup event) {
        MyahCore.get().freelook().applyCamera(event);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onChat(ClientChatReceivedEvent event) {
        String message = event.message == null ? "" : event.message.getUnformattedText();
        String formattedMessage = event.message == null ? "" : event.message.getFormattedText();
        MyahCore.get().connectionAlerts().onChat(message);
        MyahCore.get().games().onChat(message);
        if (event.type != 2) {
            Minecraft minecraft = Minecraft.getMinecraft();
            equipmentGame.tick(minecraft, MyahCore.get().games());
            equipmentGame.onChat(message);
            MyahCore.get().sessionStats().onChat(message,
                minecraft.thePlayer == null ? "" : minecraft.thePlayer.getName(),
                MyahCore.get().games().getState() == BedWarsGameState.IN_GAME);
        }
        MyahCore.get().players().onChat(message, formattedMessage);
        MyahCore.get().partyStats().onChat(message);
        MyahCore.get().teams().onChat(message);
        MyahCore.get().traps().onChat(message);
        MyahCore.get().partyAutomation().onChat(message);
        MyahCore.get().partyUtils().onChat(message);
        // Runs before the display fakers rewrite names, so it sees the server's own text.
        if (event.type != 2) MyahCore.get().splitReminder().onChat(message);
        MyahCore.get().displayFaker().rewriteChat(event);
        if (event.message != null) {
            event.message = ChatComponentUtil.applyTextRewrite(event.message,
                new java.util.function.Function<String, String>() {
                    @Override public String apply(String text) { return MyahCore.get().users().rewriteRemoteText(text); }
                });
        }
    }

    @SubscribeEvent
    public void onLocalNameFormat(PlayerEvent.NameFormat event) {
        if (event.entityPlayer == Minecraft.getMinecraft().thePlayer) {
            event.displayname = MyahCore.get().displayFaker().rewriteLocalText(event.displayname);
        } else {
            event.displayname = MyahCore.get().users().remoteDisplayName(event.entityPlayer.getName(), event.displayname);
        }
    }

    @SubscribeEvent
    public void onChatKey(GuiScreenEvent.KeyboardInputEvent.Pre event) {
        if (!(event.gui instanceof GuiChat) || (org.lwjgl.input.Keyboard.getEventKey() != org.lwjgl.input.Keyboard.KEY_RETURN
            && org.lwjgl.input.Keyboard.getEventKey() != org.lwjgl.input.Keyboard.KEY_NUMPADENTER)) return;
        try {
            GuiTextField field = ReflectionHelper.getPrivateValue(GuiChat.class, (GuiChat) event.gui,
                "inputField", "field_146415_a");
            if (field != null) EasterEgg.triggerIfMatched(field.getText());
        } catch (Throwable ignored) {
            // Chat remains vanilla if a future mapping changes the input field name.
        }
    }

    static final class AddressValidator {
        private AddressValidator() { }

        static boolean valid(String address) {
            String value = address == null ? "" : address.trim();
            if (value.isEmpty() || value.startsWith(":") || value.endsWith(":")) return false;
            int separator = value.lastIndexOf(':');
            if (separator > 0 && value.indexOf(':') == separator) {
                String port = value.substring(separator + 1);
                try {
                    int number = Integer.parseInt(port);
                    if (number < 1 || number > 65535) return false;
                } catch (NumberFormatException ignored) {
                    return false;
                }
            }
            return true;
        }
    }

    /** Forge 1.8.9 has no outgoing-chat event, so the vanilla screen is replaced before input begins. */
    private static void replaceVanillaChat(Minecraft minecraft) {
        if (!MyahCore.get().users().isIrcEnabled() || !(minecraft.currentScreen instanceof GuiChat)
            || minecraft.currentScreen instanceof IrcGuiChat) return;
        try {
            GuiTextField field = ReflectionHelper.getPrivateValue(GuiChat.class, (GuiChat) minecraft.currentScreen,
                "inputField", "field_146415_a");
            minecraft.displayGuiScreen(new IrcGuiChat(field == null ? "" : field.getText()));
        } catch (Throwable ignored) {
            // Keep vanilla chat usable if a future Forge mapping changes the input field name.
        }
    }

    private static final class IrcGuiChat extends GuiChat {
        private IrcGuiChat(String text) { super(text); }

        @Override protected void keyTyped(char typedCharacter, int keyCode) throws java.io.IOException {
            String message = inputField.getText();
            if ((keyCode == org.lwjgl.input.Keyboard.KEY_RETURN || keyCode == org.lwjgl.input.Keyboard.KEY_NUMPADENTER)
                && message.startsWith("#") && MyahCore.get().users().sendIrc(message.substring(1))) {
                mc.displayGuiScreen(null);
                return;
            }
            super.keyTyped(typedCharacter, keyCode);
        }
    }

}

