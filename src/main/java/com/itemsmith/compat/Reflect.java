package com.itemsmith.compat;

import com.itemsmith.Itemsmith;
import net.neoforged.fml.ModList;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The thin layer between Itemsmith and a mod it does not depend on.
 *
 * <p>Every integration in this package is reached by reflection rather than by compiling
 * against the other mod. That is not squeamishness: Itemsmith has to compile, load and run
 * with none of them installed, and a modpack is a place where any of them can vanish between
 * two launches. A missing class becomes a feature that quietly does not appear, never a crash
 * on somebody else's server.</p>
 *
 * <p>The rule the rest of the package follows: reflection stops here. A bridge looks things up
 * through this class and then works in Itemsmith's own types, so the logic above it is plain
 * Java that can be read and tested without any of those mods present.</p>
 */
public final class Reflect {

    private Reflect() {}

    /** Recorded for a lookup that failed, so a miss costs no more than a hit. */
    private static final Object ABSENT = new Object();

    private static final Map<String, Object> CLASSES = new ConcurrentHashMap<>();
    private static final Map<String, Object> METHODS = new ConcurrentHashMap<>();
    private static final Map<String, Object> STATICS = new ConcurrentHashMap<>();
    private static final Map<String, Boolean> WARNED = new ConcurrentHashMap<>();

    public static boolean modPresent(String modId) {
        try {
            ModList list = ModList.get();
            return list != null && list.isLoaded(modId);
        } catch (Throwable e) {
            // Asked before the mod list exists, which happens in tests and in early loading.
            return false;
        }
    }

    /** A class by name, or null. Looked up once, whether it is there or not. */
    public static Class<?> type(String name) {
        Object cached = CLASSES.get(name);
        if (cached != null) return cached == ABSENT ? null : (Class<?>) cached;

        try {
            Class<?> found = Class.forName(name);
            CLASSES.put(name, found);
            return found;
        } catch (Throwable e) {
            CLASSES.put(name, ABSENT);
            return null;
        }
    }

    /** A method by name and parameter types, or null when anything about it is missing. */
    public static Method method(String className, String methodName, Class<?>... parameters) {
        String key = className + '#' + methodName + '/' + parameters.length;
        Object cached = METHODS.get(key);
        if (cached != null) return cached == ABSENT ? null : (Method) cached;

        Class<?> owner = type(className);
        if (owner == null) {
            METHODS.put(key, ABSENT);
            return null;
        }

        try {
            Method found = owner.getMethod(methodName, parameters);
            found.setAccessible(true);
            METHODS.put(key, found);
            return found;
        } catch (Throwable e) {
            METHODS.put(key, ABSENT);
            warnOnce(key, e);
            return null;
        }
    }

    /** The value of a public static field, or null. */
    public static Object staticField(String className, String fieldName) {
        String key = className + '#' + fieldName;
        Object cached = STATICS.get(key);
        if (cached != null) return cached == ABSENT ? null : cached;

        Class<?> owner = type(className);
        if (owner == null) {
            STATICS.put(key, ABSENT);
            return null;
        }

        try {
            Field field = owner.getField(fieldName);
            field.setAccessible(true);
            Object value = field.get(null);
            STATICS.put(key, value == null ? ABSENT : value);
            return value;
        } catch (Throwable e) {
            STATICS.put(key, ABSENT);
            warnOnce(key, e);
            return null;
        }
    }

    /** Calls a static method, returning null on any failure rather than throwing. */
    public static Object callStatic(Method method, Object... arguments) {
        if (method == null) return null;

        try {
            return method.invoke(null, arguments);
        } catch (Throwable e) {
            warnOnce(method.toString(), e);
            return null;
        }
    }

    /** Calls an instance method, returning null on any failure rather than throwing. */
    public static Object call(Method method, Object target, Object... arguments) {
        if (method == null || target == null) return null;

        try {
            return method.invoke(target, arguments);
        } catch (Throwable e) {
            warnOnce(method.toString(), e);
            return null;
        }
    }

    /**
     * Says once that a lookup failed.
     *
     * <p>Once, because these sit on paths that run per tooltip and per frame: a bridge broken
     * by an update of the other mod would otherwise fill the log faster than anybody could
     * read it, and the first line is the only one that carries information.</p>
     */
    private static void warnOnce(String what, Throwable cause) {
        if (WARNED.putIfAbsent(what, Boolean.TRUE) != null) return;

        Itemsmith.LOGGER.warn("[Itemsmith] Integration lookup failed for {} ({}). "
                + "That part of the integration is off for this session.", what, cause.toString());
    }
}
