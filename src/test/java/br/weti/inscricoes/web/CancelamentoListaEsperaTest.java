package br.weti.inscricoes.web;

import br.weti.inscricoes.dominio.Atividade;
import br.weti.inscricoes.dominio.Evento;
import br.weti.inscricoes.dominio.Participante;
import br.weti.inscricoes.dominio.StatusInscricao;
import br.weti.inscricoes.dominio.TipoAtividade;
import br.weti.inscricoes.repositorio.AtividadeRepository;
import br.weti.inscricoes.repositorio.InscricaoRepository;
import br.weti.inscricoes.repositorio.ParticipanteRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import static br.weti.inscricoes.dominio.StatusInscricao.CANCELADA;
import static br.weti.inscricoes.dominio.StatusInscricao.CONFIRMADA;
import static br.weti.inscricoes.dominio.StatusInscricao.LISTA_ESPERA;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CancelamentoListaEsperaTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    InscricaoRepository inscricoes;

    @Autowired
    ParticipanteRepository participantes;

    @Autowired
    AtividadeRepository atividades;

    @Test
    void cancelarConfirmadaPromoveEsperaMaisAntiga() throws Exception {
        long confirmada1 = inscrever(1, 2);
        inscrever(2, 2);
        long espera1 = inscrever(3, 2);
        Participante davi = participantes.save(
                new Participante("Davi Rocha", "davi@exemplo.com", "UFX"));
        long espera2 = inscrever(davi.getId(), 2);

        cancelar(confirmada1);

        assertStatus(espera1, CONFIRMADA);
        assertStatus(espera2, LISTA_ESPERA);
    }

    @Test
    void cancelarEsperaNaoPromoveNinguem() throws Exception {
        inscrever(1, 2);
        inscrever(2, 2);
        long espera1 = inscrever(3, 2);
        Participante davi = participantes.save(
                new Participante("Davi Rocha", "davi@exemplo.com", "UFX"));
        long espera2 = inscrever(davi.getId(), 2);

        cancelar(espera1);

        assertStatus(espera1, CANCELADA);
        assertStatus(espera2, LISTA_ESPERA);
    }

    @Test
    void cancelarConfirmadaSemFilaApenasCancela() throws Exception {
        long inscricao = inscrever(1, 3);

        cancelar(inscricao);

        assertStatus(inscricao, CANCELADA);
    }

    @Test
    void naoPermiteCancelarInscricaoJaCancelada() throws Exception {
        long inscricao = inscrever(1, 3);
        cancelar(inscricao);

        mvc.perform(delete("/api/inscricoes/{id}", inscricao))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void promocaoNaoRevalidaLimiteDeInscricoes() throws Exception {
        long confirmada1 = inscrever(1, 2);
        inscrever(2, 2);
        long espera = inscrever(3, 2);

        inscrever(3, 1);
        inscrever(3, 3);
        inscrever(3, 5);
        Atividade auxiliar = novaAtividade("Auxiliar",
                LocalDateTime.of(2026, 12, 9, 13, 0),
                LocalDateTime.of(2026, 12, 9, 15, 0), 10);
        inscrever(3, auxiliar.getId());

        cancelar(confirmada1);

        assertStatus(espera, CONFIRMADA);
    }

    private long inscrever(long participanteId, long atividadeId) throws Exception {
        String json = mvc.perform(post("/api/inscricoes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"participanteId\": %d, \"atividadeId\": %d}"
                                .formatted(participanteId, atividadeId)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(json, "$.id")).longValue();
    }

    private void cancelar(long inscricaoId) throws Exception {
        mvc.perform(delete("/api/inscricoes/{id}", inscricaoId))
                .andExpect(status().isNoContent());
    }

    private void assertStatus(long inscricaoId, StatusInscricao esperado) {
        assertThat(inscricoes.findById(inscricaoId).orElseThrow().getStatus())
                .isEqualTo(esperado);
    }

    private Atividade novaAtividade(String titulo, LocalDateTime inicio, LocalDateTime fim, int vagas) {
        Evento evento = atividades.findById(1L).orElseThrow().getEvento();
        return atividades.save(new Atividade(evento, titulo, TipoAtividade.MINICURSO,
                inicio, fim, vagas));
    }
}
