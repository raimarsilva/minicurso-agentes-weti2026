package br.weti.inscricoes.web;

import br.weti.inscricoes.dominio.Atividade;
import br.weti.inscricoes.dominio.Evento;
import br.weti.inscricoes.dominio.Participante;
import br.weti.inscricoes.dominio.TipoAtividade;
import br.weti.inscricoes.repositorio.AtividadeRepository;
import br.weti.inscricoes.repositorio.ParticipanteRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ListaEsperaControllerTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    ParticipanteRepository participantes;

    @Autowired
    AtividadeRepository atividades;

    @Test
    void atividadeLotadaCriaInscricaoEmListaEspera() throws Exception {
        inscrever(1, 2).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CONFIRMADA"));
        inscrever(2, 2).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CONFIRMADA"));

        inscrever(3, 2)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("LISTA_ESPERA"))
                .andExpect(jsonPath("$.posicaoNaFila").value(1))
                .andExpect(jsonPath("$.vagasRestantes").value(0));
    }

    @Test
    void segundaInscricaoNaEsperaRecebeProximaPosicao() throws Exception {
        inscrever(1, 2);
        inscrever(2, 2);
        inscrever(3, 2);

        Participante davi = participantes.save(
                new Participante("Davi Rocha", "davi@exemplo.com", "UFX"));

        inscrever(davi.getId(), 2)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("LISTA_ESPERA"))
                .andExpect(jsonPath("$.posicaoNaFila").value(2));
    }

    @Test
    void naoPermiteDuplicidadeEmAtividadeConfirmada() throws Exception {
        inscrever(1, 3).andExpect(status().isCreated());

        inscrever(1, 3).andExpect(status().isUnprocessableEntity());
    }

    @Test
    void naoPermiteDuplicidadeNaListaDeEspera() throws Exception {
        inscrever(1, 2);
        inscrever(2, 2);
        inscrever(3, 2).andExpect(status().isCreated());

        inscrever(3, 2).andExpect(status().isUnprocessableEntity());
    }

    @Test
    void limiteDeInscricoesIgnoraListaDeEspera() throws Exception {
        inscrever(3, 1);
        inscrever(3, 2);
        inscrever(3, 5);

        Atividade lotada = novaAtividade("Auxiliar lotada",
                LocalDateTime.of(2026, 12, 9, 13, 0),
                LocalDateTime.of(2026, 12, 9, 15, 0), 0);

        inscrever(3, lotada.getId())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("LISTA_ESPERA"));

        inscrever(3, 3)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CONFIRMADA"));
    }

    @Test
    void choqueDeHorarioIgnoraListaDeEspera() throws Exception {
        Atividade lotada = novaAtividade("Auxiliar conflitante",
                LocalDateTime.of(2026, 12, 8, 14, 0),
                LocalDateTime.of(2026, 12, 8, 15, 0), 0);

        inscrever(1, lotada.getId())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("LISTA_ESPERA"));

        inscrever(1, 3)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CONFIRMADA"));
    }

    @Test
    void inscricaoConfirmadaRetornaPosicaoNaFilaNula() throws Exception {
        inscrever(1, 3)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CONFIRMADA"))
                .andExpect(jsonPath("$.posicaoNaFila").value(nullValue()));
    }

    @Test
    void limiteDeQuatroConfirmadasContinuaValendo() throws Exception {
        inscrever(1, 1);
        inscrever(1, 2);
        inscrever(1, 3);
        inscrever(1, 5);

        inscrever(1, 4).andExpect(status().isUnprocessableEntity());
    }

    private ResultActions inscrever(long participanteId, long atividadeId) throws Exception {
        return mvc.perform(post("/api/inscricoes")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"participanteId\": %d, \"atividadeId\": %d}"
                        .formatted(participanteId, atividadeId)));
    }

    private Atividade novaAtividade(String titulo, LocalDateTime inicio, LocalDateTime fim, int vagas) {
        Evento evento = atividades.findById(1L).orElseThrow().getEvento();
        return atividades.save(new Atividade(evento, titulo, TipoAtividade.OFICINA,
                inicio, fim, vagas));
    }
}
