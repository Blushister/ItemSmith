package com.itemsmith.compat.simplytooltips;

import com.itemsmith.Itemsmith;
import com.itemsmith.compat.Reflect;
import com.itemsmith.compat.TooltipHost;
import com.itemsmith.compat.TooltipHosts;
import com.itemsmith.visual.ItemLabel;
import com.itemsmith.visual.LabelStorage;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.lang.reflect.Constructor;
import java.util.Locale;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Hands Itemsmith's items to Simply Tooltips to draw.
 *
 * <p>It publishes a registry taking a provider that answers two questions: does this stack
 * belong to you, and if so what should the window contain. That is the whole integration:
 * Simply Tooltips keeps the window and Itemsmith keeps the contents, so neither draws over
 * the other and the item's name appears once.</p>
 *
 * <p>The provider is built as a proxy rather than by implementing their interface, because
 * Itemsmith does not compile against Simply Tooltips and must load on a server where it is
 * not installed. Everything here fails soft: a lookup that misses turns the integration off
 * and leaves Itemsmith drawing its own panel.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class SimplyTooltipsBridge {

    private SimplyTooltipsBridge() {}

    private static final String API = "net.sweenus.simplytooltips.api.";
    private static final String REGISTRY = API + "TooltipProviderRegistry";
    private static final String PROVIDER = API + "TooltipProvider";
    private static final String MODEL = API + "ModernTooltipModel";
    private static final String THEME = API + "TooltipTheme";
    private static final String BORDERS = API + "TooltipBorderStyle";

    /** Ours should win over a pack-wide default, without shouting down a more specific one. */
    private static final int PRIORITY = 100;

    private static boolean registered;

    /** The border names their mod ships, discovered once, for the editor to offer. */
    private static List<String> styles = List.of();

    public static List<String> availableStyles() {
        return styles;
    }

    /**
     * Registers the provider, once, if the mod is there.
     *
     * @return true when Simply Tooltips is now drawing Itemsmith's tooltips
     */
    public static boolean register() {
        if (registered) return true;
        if (!Reflect.modPresent(TooltipHost.SIMPLY_ID)) return false;

        Class<?> providerType = Reflect.type(PROVIDER);
        Method registerMethod = Reflect.method(REGISTRY, "register", providerType, int.class);
        if (providerType == null || registerMethod == null) return false;

        Object provider = Proxy.newProxyInstance(
                SimplyTooltipsBridge.class.getClassLoader(),
                new Class<?>[]{providerType},
                new Handler());

        if (Reflect.callStatic(registerMethod, provider, PRIORITY) == null
                && !registerMethod.getReturnType().equals(void.class)) {
            return false;
        }

        styles = readStyleNames();
        registered = true;
        // Registered, not enthroned: whether it draws a given item is that item's decision.
        Itemsmith.LOGGER.info("[Itemsmith] Simply Tooltips accepted Itemsmith's tooltip "
                + "provider; {} of its borders are offered in the editor.", styles.size());
        return true;
    }

    private static final String DEFINITION = "net.sweenus.simplytooltips.api.ThemeDefinition";

    /** Their record's seven components, in order, so a rebuild puts them all back. */
    private static final String[] COMPONENTS =
            {"colors", "motif", "border", "itemAnimStyle", "titleAnimStyle", "itemBorderShape",
             "customTextKeys"};

    /**
     * The same theme definition, wearing this item's colours and border.
     *
     * <p>Which item this is comes from the tooltip that was just gathered rather than from a
     * parameter, because the method being intercepted takes an argument of a type Itemsmith
     * does not compile against and a mixin handler must match the descriptor exactly.</p>
     *
     * @param definition what Simply Tooltips resolved on its own; may be null
     * @return a replacement, or null to leave their answer alone
     */
    public static Object restyle(Object definition) {
        ItemLabel label = TooltipHosts.drawing();
        if (definition == null || label == null) return null;
        if (TooltipHosts.owner() != TooltipHost.SIMPLY_TOOLTIPS) return null;

        Class<?> type = Reflect.type(DEFINITION);
        if (type == null || !type.isInstance(definition)) return null;

        Object colours = theme(label);
        if (colours == null) return null;

        Object[] parts = new Object[COMPONENTS.length];
        for (int i = 0; i < COMPONENTS.length; i++) {
            parts[i] = Reflect.call(Reflect.method(DEFINITION, COMPONENTS[i]), definition);
        }

        parts[0] = colours;

        String border = borderName(label);
        if (border != null) parts[2] = border;

        for (Constructor<?> candidate : type.getConstructors()) {
            if (candidate.getParameterCount() != COMPONENTS.length) continue;

            try {
                return candidate.newInstance(parts);
            } catch (Throwable e) {
                return null;
            }
        }
        return null;
    }

    /**
     * The border this item asks for, as a key Simply Tooltips will recognise, or null.
     *
     * <p>Their borders are named by constants in one class and referred to elsewhere by
     * lower-case keys, so the name the editor shows is folded down to match. A name they have
     * never heard of returns null, which leaves their own choice standing rather than a border
     * that does not exist.</p>
     */
    private static String borderName(ItemLabel label) {
        String asked = SimplyTooltipsTheme.borderStyle(label);
        if (asked == null || asked.isBlank()) return null;

        if (Reflect.staticField(BORDERS, asked) == null) return null;
        return asked.toLowerCase(java.util.Locale.ROOT);
    }

    /** Their border constants, by name, so the editor offers what this pack actually has. */
    private static List<String> readStyleNames() {
        Class<?> borders = Reflect.type(BORDERS);
        if (borders == null) return List.of();

        List<String> names = new ArrayList<>();
        for (java.lang.reflect.Field field : borders.getFields()) {
            if (field.getType() == int.class) names.add(field.getName());
        }
        names.sort(String::compareTo);
        return List.copyOf(names);
    }

    private static int styleValue(String name) {
        Object value = Reflect.staticField(BORDERS, name);
        if (value instanceof Integer number) return number;

        Object fallback = Reflect.staticField(BORDERS, "DEFAULT");
        return fallback instanceof Integer number ? number : 0;
    }

    /** Answers the two questions their interface asks, whatever order it asks them in. */
    private static final class Handler implements InvocationHandler {

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) {
            String name = method.getName();

            if ("supports".equals(name) && args != null && args.length == 1) {
                return supports(args[0]);
            }
            if ("build".equals(name) && args != null && args.length >= 2) {
                return build(args[0], args[1]);
            }
            // equals, hashCode, toString and anything they add later.
            return switch (name) {
                case "equals" -> proxy == (args == null ? null : args[0]);
                case "hashCode" -> System.identityHashCode(proxy);
                case "toString" -> "Itemsmith tooltip provider";
                default -> defaultFor(method.getReturnType());
            };
        }

        private static Object defaultFor(Class<?> type) {
            if (!type.isPrimitive()) return null;
            if (type == boolean.class) return Boolean.FALSE;
            if (type == void.class) return null;
            return 0;
        }

        private static boolean supports(Object stackArgument) {
            if (!(stackArgument instanceof ItemStack stack)) return false;

            ItemLabel label = LabelStorage.read(stack);
            // Only items the editor dressed, and only those that asked for this mod to draw
            // them. Claiming the rest is what made the preset editor pointless on a pack that
            // installs Simply Tooltips.
            return label != null && label.speaks() && label.panel().decorated()
                    && com.itemsmith.compat.TooltipHosts.hostFor(label)
                            == com.itemsmith.compat.TooltipHost.SIMPLY_TOOLTIPS;
        }

        @SuppressWarnings("unchecked")
        private static Object build(Object stackArgument, Object linesArgument) {
            if (!(stackArgument instanceof ItemStack stack)) return null;

            ItemLabel label = LabelStorage.read(stack);
            if (label == null) return null;

            List<Component> existing = linesArgument instanceof List<?> list
                    ? (List<Component>) list : List.of();

            return model(stack, label, existing);
        }
    }

    /**
     * Builds their model from ours.
     *
     * <p>Their record takes eleven pieces in a fixed order. Rather than guess at it, the
     * constructor is found by its arity and the arguments are assembled in the order their
     * accessors declare, which is the order a record's constructor takes.</p>
     */
    private static Object model(ItemStack stack, ItemLabel label, List<Component> existing) {
        Class<?> modelType = Reflect.type(MODEL);
        if (modelType == null) return null;

        Object theme = theme(label);
        if (theme == null) return null;

        Constructor<?> constructor = null;
        for (Constructor<?> candidate : modelType.getConstructors()) {
            if (candidate.getParameterCount() == 11) {
                constructor = candidate;
                break;
            }
        }
        if (constructor == null) return null;

        List<String> badges = new ArrayList<>();
        for (Component badge : com.itemsmith.client.tooltip.LabelFacts.of(stack, label).badges(label)) {
            badges.add(badge.getString());
        }

        // The lines Simply Tooltips hands over are the ones the game already gathered, which
        // means the label's own lines are in there: adding them again from LabelTooltip would
        // print the occasion and the edition twice. The first of them is the name, and it
        // becomes the title rather than being matched against one -- an affixed item is
        // renamed by Apotheosis, so the wording in the list is not always what getHoverName
        // says, and a match that misses leaves the name in the body under a heading of its
        // own.
        List<Component> body = new ArrayList<>(existing);
        String title = body.isEmpty() ? stack.getHoverName().getString()
                : body.remove(0).getString();

        try {
            return constructor.newInstance(
                    title,                                     // title, taken from the lines
                    badges,                                    // badges
                    styleValue(SimplyTooltipsTheme.borderStyle(label)),
                    List.<String>of(),                         // abilityLines: none of ours
                    List.<String>of(),                         // bodyLines: see below
                    body,                                      // extraLines, already formatted
                    theme,
                    null,                                      // upgradeSection
                    "",                                        // animKeyExtra
                    label.theme().id().toLowerCase(Locale.ROOT),
                    null);                                     // hint
        } catch (Throwable e) {
            Itemsmith.LOGGER.warn("[Itemsmith] Could not build a Simply Tooltips model ({}); "
                    + "falling back to the plain lines.", e.toString());
            return null;
        }
    }

    /** Their nineteen colour channels plus the shadow flag, from the item's accent. */
    private static Object theme(ItemLabel label) {
        Class<?> themeType = Reflect.type(THEME);
        if (themeType == null) return null;

        int[] colours = SimplyTooltipsTheme.colours(label);

        for (Constructor<?> candidate : themeType.getConstructors()) {
            int count = candidate.getParameterCount();
            if (count != colours.length && count != colours.length + 1) continue;

            Object[] arguments = new Object[count];
            for (int i = 0; i < colours.length; i++) arguments[i] = colours[i];
            if (count > colours.length) arguments[colours.length] = SimplyTooltipsTheme.textShadow();

            try {
                return candidate.newInstance(arguments);
            } catch (Throwable ignored) {
                // Try the other arity before giving up on the whole theme.
            }
        }

        // Their default is still better than no tooltip at all.
        return Reflect.callStatic(Reflect.method(THEME, "defaultTheme"));
    }
}
