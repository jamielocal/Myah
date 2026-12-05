package net.minecraftforge.fml.common.eventhandler;

/** The small cancellation contract used by Myah's plain-client bridge. */
public class Event {
    private boolean canceled;
    public boolean isCancelable() { return true; }
    public boolean isCanceled() { return canceled; }
    public void setCanceled(boolean canceled) { this.canceled = canceled; }
}
