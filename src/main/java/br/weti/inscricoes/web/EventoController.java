package br.weti.inscricoes.web;

import br.weti.inscricoes.dominio.Evento;
import br.weti.inscricoes.repositorio.AtividadeRepository;
import br.weti.inscricoes.repositorio.EventoRepository;
import br.weti.inscricoes.servico.InscricaoService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/eventos")
public class EventoController {

    private final EventoRepository eventoRepository;
    private final AtividadeRepository atividadeRepository;
    private final InscricaoService inscricaoService;

    public EventoController(EventoRepository eventoRepository,
                            AtividadeRepository atividadeRepository,
                            InscricaoService inscricaoService) {
        this.eventoRepository = eventoRepository;
        this.atividadeRepository = atividadeRepository;
        this.inscricaoService = inscricaoService;
    }

    @GetMapping
    public List<Evento> listar() {
        return eventoRepository.findAll();
    }

    @GetMapping("/{id}/atividades")
    public List<AtividadeResposta> atividades(@PathVariable Long id) {
        return atividadeRepository.findByEventoIdOrderByInicio(id).stream()
                .map(a -> new AtividadeResposta(a.getId(), a.getTitulo(), a.getTipo().name(),
                        a.getInicio(), a.getFim(), a.getVagas(), inscricaoService.vagasRestantes(a)))
                .toList();
    }

    public record AtividadeResposta(Long id, String titulo, String tipo, LocalDateTime inicio,
                                    LocalDateTime fim, int vagas, int vagasRestantes) {
    }
}
