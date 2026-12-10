package VitaFortis.demo.v1.service;

import VitaFortis.demo.exception.RevisaoDivergenteException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.function.Supplier;

/** Delimita commits sem manter locks de uma transação suspensa durante a chamada remota. */
@Service
public class PagamentoTentativaService {
    @Transactional(isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED,
            noRollbackFor = RevisaoDivergenteException.class)
    public <T> T executar(Supplier<T> operacao) { return operacao.get(); }
}
