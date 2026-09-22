package com.itemsmith.compat.legendarytooltips;

import com.itemsmith.Itemsmith;
import com.itemsmith.compat.Reflect;
import com.itemsmith.visual.ItemLabel;
import com.itemsmith.visual.LabelStorage;
import com.itemsmith.visual.PanelLayout;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/**
 * Colours an Itemsmith tooltip through Iceberg's own event, rather than by force.
 *
 * <p>Found after two mixins into Legendary Tooltips were proved, from its own debug log, to be
 * prepared and then never applied to anything. Iceberg -- the library Legendary Tooltips draws
 * through -- publishes {@code RenderTooltipEvents.COLOREXT}, an event with a public
 * {@code register}, whose listeners return the four colours a tooltip is painted with. That is
 * a supported way in, and it is the same one Legendary Tooltips itself uses.</p>
 *
 * <p>Registered late, on the first tooltip, so that this listener runs after the ones every
 * mod added while loading. For an item Itemsmith never dressed it hands back the colours it
 * was given, unchanged, which leaves every other tooltip on the server exactly as it was.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class IcebergColours {

    private IcebergColours() {}

    private static final String EVENTS =
            "com.anthonyhilyard.iceberg.events.client.RenderTooltipEvents";
    private static final String COLOUR_EXT = EVENTS + "$ColorExt";
    private static final String COLOUR_RESULT = EVENTS + "$ColorExtResult";
    private static final String EVENT = "com.anthonyhilyard.iceberg.events.Event";

    private static boolean registered;
    private static boolean usable;

    /**
     * Registers the listener, once.
     *
     * @return true when Itemsmith's colours will reach the window Iceberg paints
     */
    public static boolean register() {
        if (registered) return usable;
        registered = true;

        Class<?> listenerType = Reflect.type(COLOUR_EXT);
        Object event = Reflect.staticField(EVENTS, "COLOREXT");
        Method add = Reflect.method(EVENT, "register", Object.class);
        if (listenerType == null || event == null || add == null) return false;

        Object listener = Proxy.newProxyInstance(IcebergColours.class.getClassLoader(),
                new Class<?>[]{listenerType}, new Handler());

        Reflect.call(add, event, listener);
        usable = true;

        Itemsmith.LOGGER.info("[Itemsmith] Iceberg is carrying Itemsmith's tooltip colours.");
        return true;
    }

    /**
     * Answers the one question the interface asks, and nothing else.
     *
     * <p>The event is a chain: Iceberg builds a result from the tooltip's own colours, passes
     * it through every listener in turn, and applies what the last one hands back. So a
     * listener with nothing to say returns the four numbers it was given -- which both keeps
     * whatever Legendary Tooltips decided a moment earlier and, unlike returning null, does
     * not leave the next link holding nothing. Null was dereferenced on the very next
     * tooltip.</p>
     */
    private static final class Handler implements InvocationHandler {

        /** Where the running colours sit in their signature, after stack, graphics, x, y, font. */
        private static final int FIRST_COLOUR = 5;

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) {
            if (!"onColor".equals(method.getName())) {
                return switch (method.getName()) {
                    case "equals" -> args != null && args.length == 1 && proxy == args[0];
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "toString" -> "Itemsmith tooltip colours";
                    default -> null;
                };
            }

            Object unchanged = passThrough(args);
            if (args == null || args.length <= FIRST_COLOUR + 3) return unchanged;
            if (!(args[0] instanceof ItemStack stack)) return unchanged;

            Object ours = colours(stack);
            return ours != null ? ours : unchanged;
        }

        /** The colours as they arrived, which is this listener saying it has no opinion. */
        private static Object passThrough(Object[] args) {
            if (args == null || args.length <= FIRST_COLOUR + 3) return null;

            return result(asInt(args[FIRST_COLOUR]), asInt(args[FIRST_COLOUR + 1]),
                    asInt(args[FIRST_COLOUR + 2]), asInt(args[FIRST_COLOUR + 3]));
        }

        private static int asInt(Object value) {
            return value instanceof Integer number ? number : 0;
        }
    }

    /** The four colours this item's panel wants, or null when the item is not ours. */
    private static Object colours(ItemStack stack) {
        if (stack.isEmpty()) return null;

        ItemLabel label = LabelStorage.read(stack);
        if (label == null) return null;

        PanelLayout panel = label.panel();
        if (!panel.decorated()) return null;

        int accent = label.color();
        int background = panel.background(accent);

        return result(background, darken(background),
                panel.borderStart(accent), panel.borderEnd(accent));
    }

    /** Iceberg's record: background start and end, then border start and end. */
    private static Object result(int backgroundStart, int backgroundEnd,
                                 int borderStart, int borderEnd) {
        Class<?> type = Reflect.type(COLOUR_RESULT);
        if (type == null) return null;

        for (Constructor<?> candidate : type.getConstructors()) {
            if (candidate.getParameterCount() != 4) continue;

            try {
                return candidate.newInstance(backgroundStart, backgroundEnd,
                        borderStart, borderEnd);
            } catch (Throwable e) {
                return null;
            }
        }
        return null;
    }

    /** The background fades downward instead of sitting flat, the way a vanilla one does. */
    private static int darken(int argb) {
        int a = argb >>> 24;
        int r = (((argb >> 16) & 0xFF) * 3) / 4;
        int g = (((argb >> 8) & 0xFF) * 3) / 4;
        int b = ((argb & 0xFF) * 3) / 4;
        return (a << 24) | (r << 16) | (g << 8) | b;
    }
}
