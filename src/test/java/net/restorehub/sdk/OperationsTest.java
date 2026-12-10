package net.restorehub.sdk;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.HashSet;
import org.junit.jupiter.api.Test;

class OperationsTest {
    @Test
    void coversAll182Operations() {
        assertEquals(182, Operations.COUNT);
        assertEquals(182, Operations.ALL.size());
        assertEquals(182, new HashSet<>(Operations.ALL.stream().map(o -> o.httpMethod() + " " + o.path()).toList()).size());
    }

    @Test
    void everyOperationHasAGeneratedMethod() throws Exception {
        for (Operations.Operation op : Operations.ALL) {
            Class<?> c = Class.forName("net.restorehub.sdk.resources." + op.resourceClass());
            assertTrue(Arrays.stream(c.getMethods()).map(Method::getName).anyMatch(op.javaMethod()::equals), op.toString());
        }
    }
}
