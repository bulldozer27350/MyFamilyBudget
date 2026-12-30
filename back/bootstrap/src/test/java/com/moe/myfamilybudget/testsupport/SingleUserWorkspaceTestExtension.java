package com.moe.myfamilybudget.testsupport;

import java.lang.reflect.Method;

import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.InvocationInterceptor;
import org.junit.jupiter.api.extension.ReflectiveInvocationContext;

import com.moe.myfamilybudget.infra.jpa.workspace.WorkspaceContext;

/**
 * Extension JUnit 5 auto-détectée (local et GitHub Actions) positionnant
 * {@link WorkspaceContext#SINGLE_USER_WORKSPACE_ID} autour des tests historiques de {@code bootstrap}
 * qui court-circuitent le filtre HTTP.
 *
 * <p>Les tests de {@code com.moe.myfamilybudget.config} (filtres, sécurité, contexte explicite)
 * restent volontairement exclus afin de vérifier le comportement réel sans Workspace implicite.</p>
 */
public class SingleUserWorkspaceTestExtension implements InvocationInterceptor {

    @Override
    public void interceptTestMethod(Invocation<Void> invocation,
                                    ReflectiveInvocationContext<Method> invocationContext,
                                    ExtensionContext extensionContext) throws Throwable {
        runScoped(invocation, extensionContext);
    }

    @Override
    public void interceptTestTemplateMethod(Invocation<Void> invocation,
                                            ReflectiveInvocationContext<Method> invocationContext,
                                            ExtensionContext extensionContext) throws Throwable {
        runScoped(invocation, extensionContext);
    }

    @Override
    public void interceptBeforeEachMethod(Invocation<Void> invocation,
                                          ReflectiveInvocationContext<Method> invocationContext,
                                          ExtensionContext extensionContext) throws Throwable {
        runScoped(invocation, extensionContext);
    }

    private static void runScoped(Invocation<Void> invocation, ExtensionContext extensionContext) throws Throwable {
        Class<?> testClass = extensionContext.getTestClass().orElse(null);
        if (testClass != null && testClass.getPackageName().startsWith("com.moe.myfamilybudget.config")) {
            invocation.proceed();
            return;
        }
        try {
            WorkspaceContext.callInWorkspace(WorkspaceContext.SINGLE_USER_WORKSPACE_ID, () -> {
                try {
                    invocation.proceed();
                    return null;
                } catch (Throwable t) {
                    throw new WrappedThrowable(t);
                }
            });
        } catch (WrappedThrowable wrapped) {
            throw wrapped.getCause();
        }
    }

    private static final class WrappedThrowable extends RuntimeException {
        WrappedThrowable(Throwable cause) {
            super(cause);
        }
    }
}
