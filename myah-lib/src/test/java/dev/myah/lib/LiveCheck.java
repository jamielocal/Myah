package dev.myah.lib;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * End-to-end check against a running myah server that accepts any name verification (a local test server).
 * It registers two throwaway accounts, so never point it at the live service.
 */
public final class LiveCheck {
    public static void main(String[] args) throws Exception {
        java.net.URI endpoint = args.length == 0 ? null : java.net.URI.create(args[0]);
        if (endpoint == null || !"ws".equals(endpoint.getScheme()) || !"127.0.0.1".equals(endpoint.getHost())) {
            throw new IllegalArgumentException("Local test server only");
        }
        try (MyahClient alice = MyahClient.builder("LiveCheck").url(args[0]).build(); MyahClient bob = MyahClient.builder("LiveCheck").url(args[0]).build();
             MyahClient guest = MyahClient.builder("LiveCheck").url(args[0]).build()) {
            Account account = get(alice.register("lib_alice", "correct horse battery staple"));
            get(bob.register("lib_bob", "correct horse battery staple"));
            check(alice.isSignedIn() && "lib_alice".equals(account.username), "register signs in");
            check(status(guest.login("lib_alice", "wrong password here!")) == 401, "bad password is 401");
            check(status(guest.lookup(Arrays.asList("AliceMC"))) == 401, "signed-out calls are 401");

            AtomicInteger joins = new AtomicInteger();
            Presence presence = Presence.of("AliceMC").nick("Ghost").rank("YOUTUBE").stars(250).server("mc.hypixel.net:25565");
            get(alice.publish(presence, serverId -> joins.incrementAndGet()));
            check(joins.get() == 1, "unverified name triggers one Mojang join");
            get(alice.publish(presence, serverId -> joins.incrementAndGet()));
            check(joins.get() == 1, "verified name is not joined again");

            Map<String, MyahUser> users = get(bob.lookup(Arrays.asList("AliceMC", "Nobody", "bad name")));
            MyahUser seen = users.get("alicemc");
            check(users.size() == 1 && "lib_alice".equals(seen.username) && "Ghost".equals(seen.nick)
                && "YOUTUBE".equals(seen.rank) && seen.stars == 250, "other users see the published identity");
            check("LiveCheck".equals(seen.client), "other users see which client you use");

            check("lib_alice".equals(get(bob.addFriend("lib_alice"))), "add friend");
            List<Friend> friends = get(bob.friendsOn("play.hypixel.net"));
            check(friends.size() == 1 && friends.get(0).online(), "friend is on the same server");
            check(get(bob.friends()).size() == 1, "friend list");

            LinkedBlockingQueue<ChatMessage> inbox = new LinkedBlockingQueue<ChatMessage>();
            AutoCloseable subscription = bob.subscribeChat(inbox::add, failure -> System.out.println("chat: " + failure));
            Thread.sleep(1000L);
            get(alice.sendChat("hello from the library"));
            ChatMessage message = inbox.poll(10, TimeUnit.SECONDS);
            check(message != null && "lib_alice".equals(message.username) && "hello from the library".equals(message.message), "chat stream");
            subscription.close();

            BedWarsStats stats = get(guest.stats(UUID.fromString("94a49820-5dae-4378-9212-13be0582d081")));
            check(stats.found && stats.finalKills == 12, "guest stats");
            check(get(alice.stats(UUID.fromString("94a49820-5dae-4378-9212-13be0582d081"))).found, "signed-in stats");

            UUID target = UUID.fromString("94a49820-5dae-4378-9212-13be0582d081");
            check(get(alice.submitTag(target, "SomePlayer", "testing the tag route")) > 0, "submit a community tag");
            check(get(alice.playerStats(target)).bedwars.finalKills == 12, "full player stats");
            check(get(bob.urchinTags(Arrays.asList("SomePlayer"))).get("someplayer").get(0).label.equals("Sniper"), "urchin tags");

            // Partner sign-in: a ticket signed the way a partner backend signs it.
            String secret = args.length > 1 ? args[1] : "";
            try (MyahClient partnerUser = MyahClient.builder("LiveCheck").url(args[0]).build()) {
                LinkedBlockingQueue<Account> signedIn = new LinkedBlockingQueue<Account>();
                partnerUser.keepPartnerSession(() -> ticket(secret), signedIn::add, failure -> System.out.println("partner: " + failure));
                Account partner = signedIn.poll(10, TimeUnit.SECONDS);
                check(partner != null && "PartnerPlayer".equals(partner.username) && partner.expiresIn == 43200L, "partner sign-in");
                get(partnerUser.sendChat("hello from a partner client"));
                get(partnerUser.publish(Presence.of("PartnerMC").server("mc.hypixel.net"), serverId -> { }));
                check("LiveCheck".equals(get(bob.lookup(Arrays.asList("PartnerMC"))).get("partnermc").client), "partner verified presence");
                check(get(partnerUser.stats(target)).found, "partner stats");
                String once = ticket(secret);
                get(partnerUser.loginWithTicket(once));
                check(status(guest.loginWithTicket(once)) == 401, "used ticket is refused");
                check(status(guest.loginWithTicket(ticket("wrong-secret-wrong-secret-wrong-secret"))) == 401, "forged ticket is refused");
            }

            get(alice.leave());
            check(get(bob.lookup(Arrays.asList("AliceMC"))).isEmpty(), "leaving removes presence");

            get(alice.publish(presence, serverId -> { }));
            CompletableFuture<Void> leaving = alice.leave();
            alice.signOut();
            get(leaving);
            check(get(bob.lookup(Arrays.asList("AliceMC"))).isEmpty(), "leave completes through immediate sign-out");
            alice.useAccount(account.token, account.username);

            // keepPresence must republish straight away after leaving and rejoining.
            final Presence[] current = {presence};
            AutoCloseable keeping = alice.keepPresence(() -> current[0], serverId -> { }, failure -> System.out.println("presence: " + failure));
            Thread.sleep(2500L);
            check(get(bob.lookup(Arrays.asList("AliceMC"))).size() == 1, "keepPresence publishes");
            current[0] = null;
            Thread.sleep(2500L);
            get(alice.leave());
            current[0] = presence;
            Thread.sleep(3000L);
            check(get(bob.lookup(Arrays.asList("AliceMC"))).size() == 1, "keepPresence republishes after rejoining");
            keeping.close();
            System.out.println("LIVE CHECK PASSED");
        }
    }

    private static String ticket(String secret) throws Exception {
        java.util.Base64.Encoder base64 = java.util.Base64.getUrlEncoder().withoutPadding();
        String json = "{\"partner\":\"livecheck\",\"sub\":\"1\",\"name\":\"PartnerPlayer\",\"exp\":"
            + (System.currentTimeMillis() / 1000 + 120) + ",\"nonce\":\"" + UUID.randomUUID() + "\"}";
        String body = base64.encodeToString(json.getBytes("UTF-8"));
        javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
        mac.init(new javax.crypto.spec.SecretKeySpec(secret.getBytes("UTF-8"), "HmacSHA256"));
        return body + "." + base64.encodeToString(mac.doFinal(body.getBytes("US-ASCII")));
    }

    private static <T> T get(CompletableFuture<T> future) throws Exception { return future.get(20, TimeUnit.SECONDS); }

    private static int status(CompletableFuture<?> future) throws Exception {
        try {
            future.get(20, TimeUnit.SECONDS);
            return 200;
        } catch (ExecutionException failure) {
            return failure.getCause() instanceof MyahException ? ((MyahException) failure.getCause()).status() : -1;
        }
    }

    private static void check(boolean condition, String what) {
        if (!condition) throw new AssertionError("FAILED: " + what);
        System.out.println("ok  " + what);
    }
}
