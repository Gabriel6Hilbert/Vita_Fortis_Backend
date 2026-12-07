package VitaFortis.demo.v1.service;

import VitaFortis.demo.v1.dto.AtendimentoDto;
import VitaFortis.demo.v1.entity.ConfiguracaoAtendimento;
import VitaFortis.demo.v1.repository.ConfiguracaoAtendimentoRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AtendimentoService {
    private final ConfiguracaoAtendimentoRepository configuracoes;
    private final AtendimentoDto contatosDaLoja;

    public AtendimentoService(ConfiguracaoAtendimentoRepository configuracoes,
                              @Value("${vitafortis.loja.telefone:}") String telefone,
                              @Value("${vitafortis.atendimento.email:${vitafortis.loja.email:}}") String email) {
        this.configuracoes = configuracoes;
        String numero = telefone.replaceAll("[^0-9]", "");
        if (numero.length() == 10 || numero.length() == 11) numero = "55" + numero;
        boolean valido = numero.matches("[1-9][0-9]{7,14}");
        contatosDaLoja = new AtendimentoDto(valido ? numero : "", valido ? numero : "", email.trim(),
                "", "", valido, valido, !email.isBlank());
    }

    @Transactional(readOnly = true)
    public AtendimentoDto configuracao() {
        return configuracoes.findById(ConfiguracaoAtendimento.ID).map(ConfiguracaoAtendimento::dados)
                .orElse(contatosDaLoja);
    }

    @Transactional(readOnly = true)
    public AtendimentoDto canaisPublicos() {
        var c = configuracao();
        return new AtendimentoDto(c.whatsappAtivo() ? c.whatsapp() : "", c.telefoneAtivo() ? c.telefone() : "",
                c.emailAtivo() ? c.email() : "", c.horario(), c.whatsappAtivo() ? c.mensagem() : "",
                c.whatsappAtivo(), c.telefoneAtivo(), c.emailAtivo());
    }

    @Transactional
    public AtendimentoDto salvar(AtendimentoDto dados) {
        if (dados.emailAtivo() && dados.email().isBlank()) {
            throw new IllegalArgumentException("Informe o e-mail antes de ativar o canal.");
        }
        var normalizado = new AtendimentoDto(numero(dados.whatsapp(), dados.whatsappAtivo()),
                numero(dados.telefone(), dados.telefoneAtivo()), dados.email().trim(),
                dados.horario().trim(), dados.mensagem().trim(),
                dados.whatsappAtivo(), dados.telefoneAtivo(), dados.emailAtivo());
        configuracoes.save(new ConfiguracaoAtendimento(normalizado));
        return normalizado;
    }

    private String numero(String valor, boolean ativo) {
        String numero = valor.trim().replaceAll("[() .-]", "");
        if (numero.isEmpty() && !ativo) return "";
        if (!numero.matches("[+]?[1-9][0-9]{7,14}")) {
            throw new IllegalArgumentException("Informe um telefone com o código do país e o DDD.");
        }
        return numero.replace("+", "");
    }
}
