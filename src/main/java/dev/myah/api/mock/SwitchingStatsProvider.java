package dev.myah.api.mock;

import dev.myah.api.ProviderStatus;import dev.myah.api.stats.*;import dev.myah.config.MyahConfig;import java.util.UUID;import java.util.concurrent.CompletableFuture;
public final class SwitchingStatsProvider implements StatsProvider {private final StatsProvider real;private final MockStatsProvider mock;private final MyahConfig config;public SwitchingStatsProvider(StatsProvider real,MockStatsProvider mock,MyahConfig config){this.real=real;this.mock=mock;this.config=config;}private StatsProvider active(){return config.developer.debug&&config.developer.mockProviders?mock:real;}@Override public String getId(){return active().getId();}@Override public CompletableFuture<PlayerStatsResult> lookup(UUID u,String n){return active().lookup(u,n);}@Override public ProviderStatus getStatus(){return active().getStatus();}@Override public boolean isEnabled(){return active().isEnabled();}@Override public void clearCache(){real.clearCache();mock.clearCache();}}

