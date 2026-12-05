package dev.myah.lunar;

import net.minecraftforge.fml.relauncher.ReflectionHelper;
import org.junit.Test;
import static org.junit.Assert.*;

public final class ReflectionHelperTest {
    @Test public void readsAndWritesInheritedPrivateFieldsUsingNameFallbacks() {
        Child target = new Child();
        assertEquals("initial", ReflectionHelper.getPrivateValue(Child.class, target, "missing", "value"));
        ReflectionHelper.setPrivateValue(Child.class, target, "updated", "missing", "value");
        assertEquals("updated", ReflectionHelper.getPrivateValue(Child.class, target, "value"));
    }

    @Test public void fallsBackFromMcpToSrgNamesForFieldsAndMethods() throws Exception {
        SrgTarget target = new SrgTarget();
        assertEquals("session", ReflectionHelper.getPrivateValue(SrgTarget.class, target, "session", "field_71449_j"));
        Object result = ReflectionHelper.findMethod(SrgTarget.class, target,
            new String[] {"getMinecraft", "func_71410_x"}).invoke(target);
        assertSame(target, result);
    }

    @Test public void findsInheritedPrivateMethodsWithTheirExactParameterTypes() throws Exception {
        Child target = new Child();
        assertEquals("initial7", ReflectionHelper.findMethod(Child.class, target,
            new String[] {"missing", "append"}, int.class).invoke(target, 7));
    }

    @Test(expected = IllegalArgumentException.class) public void reportsUnavailableMembersWithoutReturningAnUnrelatedField() {
        ReflectionHelper.findField(Child.class, "notPresent");
    }

    private static class Parent {
        private String value = "initial";
        private String append(int suffix) { return value + suffix; }
    }
    private static final class Child extends Parent { }
    private static final class SrgTarget {
        private String field_71449_j = "session";
        private SrgTarget func_71410_x() { return this; }
    }
}
