package ma.municity.service;

import jakarta.ejb.SessionContext;
import jakarta.persistence.EntityManager;
import static org.mockito.Mockito.*;

final class InstructionTestSupport {
    static InstructionService agent(EntityManager em, String sub) {
        var service = new InstructionService();
        service.em = em;
        service.contexte = mock(SessionContext.class);
        when(service.contexte.getCallerPrincipal()).thenReturn(() -> sub);
        when(service.contexte.isCallerInRole("guichet".equals(sub) ? "AGENT_GUICHET" : "INSTRUCTEUR"))
                .thenReturn(true);
        return service;
    }
}
