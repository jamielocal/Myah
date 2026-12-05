package net.minecraftforge.fml.common.eventhandler;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Reflection dispatch avoids Forge's generated listeners and loader lifecycle dependencies. */
public class EventBus {
    private volatile List<Handler> handlers = Collections.emptyList();

    public synchronized void register(Object listener) {
        for (Handler handler : handlers) if (handler.listener == listener) return;
        List<Handler> updated = new ArrayList<Handler>(handlers);
        for (Method method : listener.getClass().getMethods()) {
            SubscribeEvent subscription = method.getAnnotation(SubscribeEvent.class);
            if (subscription == null) continue;
            Class<?>[] parameters = method.getParameterTypes();
            if (parameters.length != 1 || !Event.class.isAssignableFrom(parameters[0])) {
                throw new IllegalArgumentException("Compatibility event handler must accept exactly one Event");
            }
            method.setAccessible(true);
            updated.add(new Handler(listener, method, parameters[0], subscription));
        }
        Collections.sort(updated, new Comparator<Handler>() {
            @Override public int compare(Handler left, Handler right) {
                return Integer.compare(left.subscription.priority().ordinal(), right.subscription.priority().ordinal());
            }
        });
        handlers = Collections.unmodifiableList(updated);
    }

    public synchronized void unregister(Object listener) {
        List<Handler> updated = new ArrayList<Handler>();
        for (Handler handler : handlers) if (handler.listener != listener) updated.add(handler);
        handlers = Collections.unmodifiableList(updated);
    }

    public boolean post(Event event) {
        for (Handler handler : handlers) {
            if (!handler.eventType.isInstance(event) || event.isCanceled() && !handler.subscription.receiveCanceled()) continue;
            try {
                handler.method.invoke(handler.listener, event);
            } catch (IllegalAccessException failure) {
                throw new IllegalStateException("Could not invoke a Myah compatibility event handler", failure);
            } catch (InvocationTargetException failure) {
                Throwable cause = failure.getCause();
                if (cause instanceof Error) throw (Error) cause;
                if (cause instanceof RuntimeException) throw (RuntimeException) cause;
                throw new IllegalStateException("Myah compatibility event handler failed", cause);
            }
        }
        return event.isCancelable() && event.isCanceled();
    }

    private static final class Handler {
        final Object listener;
        final Method method;
        final Class<?> eventType;
        final SubscribeEvent subscription;
        Handler(Object listener, Method method, Class<?> eventType, SubscribeEvent subscription) {
            this.listener = listener;
            this.method = method;
            this.eventType = eventType;
            this.subscription = subscription;
        }
    }
}
