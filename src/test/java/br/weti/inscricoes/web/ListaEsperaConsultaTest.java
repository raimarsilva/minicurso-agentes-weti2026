package br.weti.inscricoes.web;

import br.weti.inscricoes.dominio.Participante;
import br.weti.inscricoes.repositorio.ParticipanteRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ListaEsperaConsultaTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    ParticipanteRepository participantes;

    @Test
    void listaEsperaEmOrdemComPosicaoNomeEDataHora() throws Exception {
        inscrever(1, 2);
        inscrever(2, 2);
        inscrever(3, 2);
        Participante davi = participantes.save(
                new Participante("Davi Rocha", "davi@exemplo.com", "UFX"));
        inscrever(davi.getId(), 2);

        mvc.perform(get("/api/atividades/2/lista-espera"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].posicao").value(1))
                .andExpect(jsonPath("$[0].participanteId").value(3))
                .andExpect(jsonPath("$[0].nome").value("Carla Dias"))
                .andExpect(jsonPath("$[0].dataHora").isNotEmpty())
                .andExpect(jsonPath("$[1].posicao").value(2))
                .andExpect(jsonPath("$[1].participanteId").value(davi.getId()))
                .andExpect(jsonPath("$[1].nome").value("Davi Rocha"));
    }

    @Test
    void atividadeInexistenteRetorna404() throws Exception {
        mvc.perform(get("/api/atividades/999/lista-espera"))
                .andExpect(status().isNotFound());
    }

    @Test
    void atividadeSemEsperaRetornaListaVazia() throws Exception {
        mvc.perform(get("/api/atividades/1/lista-espera"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void exemploDaSpecPromoveOPrimeiroDaFila() throws Exception {
        long i1 = inscreverId(1, 2);
        inscrever(2, 2);
        inscrever(3, 2);

        mvc.perform(get("/api/atividades/2/lista-espera"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].participanteId").value(3));

        mvc.perform(delete("/api/inscricoes/{id}", i1))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/atividades/2/lista-espera"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    private void inscrever(long participanteId, long atividadeId) throws Exception {
        inscreverId(participanteId, atividadeId);
    }

    private long inscreverId(long participanteId, long atividadeId) throws Exception {
        String json = mvc.perform(post("/api/inscricoes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"participanteId\": %d, \"atividadeId\": %d}"
                                .formatted(participanteId, atividadeId)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) com.jayway.jsonpath.JsonPath.read(json, "$.id")).longValue();
    }
}
