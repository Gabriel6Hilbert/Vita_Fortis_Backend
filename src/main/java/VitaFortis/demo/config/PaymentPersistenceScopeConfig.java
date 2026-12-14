package VitaFortis.demo.config;

import jakarta.persistence.EntityManagerFactory;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.servlet.AsyncHandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Mantém o Open-in-View das outras rotas, isolando somente o coordenador de pagamento. */
@Configuration(proxyBeanMethods = false)
public class PaymentPersistenceScopeConfig implements WebMvcConfigurer {
    private final ObjectProvider<EntityManagerFactory> factories;

    public PaymentPersistenceScopeConfig(ObjectProvider<EntityManagerFactory> factories) {
        this.factories = factories;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new AsyncHandlerInterceptor() {
            private final String attribute = PaymentPersistenceScopeConfig.class.getName() + ".context";

            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
                if (!"POST".equals(request.getMethod())) return true;
                EntityManagerFactory factory = factories.getIfAvailable();
                if (factory == null || !TransactionSynchronizationManager.hasResource(factory)) return true;
                if (TransactionSynchronizationManager.isActualTransactionActive())
                    throw new IllegalStateException("O coordenador de pagamento exige entrada sem transação ativa");
                // O interceptor padrão já abriu o contexto da requisição. Suspender sua vinculação
                // faz cada transação curta usar um EM novo, liberado no commit (inclusive sua conexão).
                Object holder = TransactionSynchronizationManager.unbindResource(factory);
                request.setAttribute(attribute, new SuspendedContext(factory, holder));
                return true;
            }

            private void restore(HttpServletRequest request) {
                if (request.getAttribute(attribute) instanceof SuspendedContext suspended) {
                    request.removeAttribute(attribute);
                    TransactionSynchronizationManager.bindResource(suspended.factory(), suspended.holder());
                }
            }

            @Override
            public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception exception) {
                restore(request); // O Open-in-View padrão fecha seu próprio contexto em seguida.
            }

            @Override
            public void afterConcurrentHandlingStarted(HttpServletRequest request, HttpServletResponse response, Object handler) {
                restore(request);
            }
        }).addPathPatterns("/api/v1/pedidos", "/api/v1/pedidos/*/conciliar").order(Integer.MAX_VALUE);
    }

    private record SuspendedContext(EntityManagerFactory factory, Object holder) {}
}
