package br.weti.inscricoes.web;

import br.weti.inscricoes.dominio.Inscricao;
import br.weti.inscricoes.servico.InscricaoService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.IntStream;

@RestController
@RequestMapping("/api/atividades")
public class AtividadeController {

    private final InscricaoService inscricaoService;

    public AtividadeController(InscricaoService inscricaoService) {
        this.inscricaoService = inscricaoService;
    }

    @GetMapping("/{id}/lista-espera")
    public List<InscricaoNaListaEspera> listaEspera(@PathVariable Long id) {
        List<Inscricao> fila = inscricaoService.listaEspera(id);
        return IntStream.range(0, fila.size())
                .mapToObj(n -> {
                    Inscricao inscricao = fila.get(n);
                    return new InscricaoNaListaEspera(
                            n + 1,
                            inscricao.getParticipante().getId(),
                            inscricao.getParticipante().getNome(),
                            inscricao.getDataHora());
                })
                .toList();
    }

    public record InscricaoNaListaEspera(int posicao, Long participanteId, String nome,
                                         LocalDateTime dataHora) {
    }
}
