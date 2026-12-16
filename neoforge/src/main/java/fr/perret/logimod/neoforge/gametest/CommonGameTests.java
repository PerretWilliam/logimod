package fr.perret.logimod.neoforge.gametest;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Locale;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestRegistry;
import net.minecraft.gametest.framework.StructureUtils;
import net.minecraft.gametest.framework.TestFunction;

/**
 * Registers the GameTests of {@code common} with their template used verbatim, as Fabric does. NeoForge's own
 * registration prefixes the template with the class name unless NeoForge annotations are present, and {@code common}
 * cannot use them.
 */
public final class CommonGameTests {
    private CommonGameTests() {}

    public static void register(Class<?> testClass) {
        for (Method method : testClass.getDeclaredMethods()) {
            GameTest test = method.getAnnotation(GameTest.class);
            if (test == null) {
                continue;
            }
            if (!Modifier.isStatic(method.getModifiers())) {
                throw new IllegalStateException("GameTest methods must be static: " + method);
            }
            String name = testClass.getSimpleName().toLowerCase(Locale.ROOT) + "."
                    + method.getName().toLowerCase(Locale.ROOT);
            GameTestRegistry.getAllTestFunctions()
                    .add(new TestFunction(
                            test.batch(),
                            name,
                            test.template(),
                            StructureUtils.getRotationForRotationSteps(test.rotationSteps()),
                            test.timeoutTicks(),
                            test.setupTicks(),
                            test.required(),
                            test.manualOnly(),
                            test.attempts(),
                            test.requiredSuccesses(),
                            test.skyAccess(),
                            helper -> invoke(method, helper)));
        }
    }

    private static void invoke(Method method, GameTestHelper helper) {
        try {
            method.invoke(null, helper);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        } catch (InvocationTargetException e) {
            // Let GameTest assertions reach the framework unwrapped, so failures are reported, not crashed.
            if (e.getCause() instanceof RuntimeException runtime) {
                throw runtime;
            }
            throw new IllegalStateException(e.getCause());
        }
    }
}
