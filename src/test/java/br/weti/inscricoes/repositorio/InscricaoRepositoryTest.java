package br.weti.inscricoes.repositorio;

import br.weti.inscricoes.dominio.Atividade;
import br.weti.inscricoes.dominio.Inscricao;
import br.weti.inscricoes.dominio.Participante;
import br.weti.inscricoes.dominio.StatusInscricao;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

import static br.weti.inscricoes.dominio.StatusInscricao.CANCELADA;
import static br.weti.inscricoes.dominio.StatusInscricao.CONFIRMADA;
import static br.weti.inscricoes.dominio.StatusInscricao.LISTA_ESPERA;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Transactional
class InscricaoRepositoryTest {

    @Autowired
    InscricaoRepository inscricoes;

    @Autowired
    AtividadeRepository atividades;

    @Autowired
    ParticipanteRepository participantes;

    private Inscricao salvar(Long participanteId, Long atividadeId, LocalDateTime dataHora,
                             StatusInscricao status) {
        Participante participante = participantes.findById(participanteId).orElseThrow();
        Atividade atividade = atividades.findById(atividadeId).orElseThrow();
        Inscricao inscricao = new Inscricao(participante, atividade, dataHora);
        if (status == LISTA_ESPERA) {
            inscricao.entrarNaListaEspera();
        } else if (status == CANCELADA) {
            inscricao.cancelar();
        }
        return inscricoes.save(inscricao);
    }

    @Test
    void contaInscricoesPorAtividadeEStatus() {
        salvar(1L, 2L, LocalDateTime.of(2026, 12, 1, 10, 0), CONFIRMADA);
        salvar(2L, 2L, LocalDateTime.of(2026, 12, 1, 10, 1), CONFIRMADA);
        salvar(3L, 2L, LocalDateTime.of(2026, 12, 1, 10, 2), LISTA_ESPERA);

        assertThat(inscricoes.countByAtividadeIdAndStatus(2L, CONFIRMADA)).isEqualTo(2);
        assertThat(inscricoes.countByAtividadeIdAndStatus(2L, LISTA_ESPERA)).isEqualTo(1);
    }

    @Test
    void listaEsperaEmOrdemDeChegada() {
        salvar(3L, 2L, LocalDateTime.of(2026, 12, 1, 10, 2), LISTA_ESPERA);
        salvar(2L, 2L, LocalDateTime.of(2026, 12, 1, 10, 1), LISTA_ESPERA);
        salvar(1L, 2L, LocalDateTime.of(2026, 12, 1, 10, 0), LISTA_ESPERA);

        List<Inscricao> fila = inscricoes
                .findByAtividadeIdAndStatusOrderByDataHoraAscIdAsc(2L, LISTA_ESPERA);

        assertThat(fila).extracting(i -> i.getParticipante().getId())
                .containsExactly(1L, 2L, 3L);
    }

    @Test
    void buscaEsperaMaisAntiga() {
        salvar(2L, 2L, LocalDateTime.of(2026, 12, 1, 10, 1), LISTA_ESPERA);
        salvar(1L, 2L, LocalDateTime.of(2026, 12, 1, 10, 0), LISTA_ESPERA);
        salvar(3L, 2L, LocalDateTime.of(2026, 12, 1, 10, 2), LISTA_ESPERA);

        Inscricao primeira = inscricoes
                .findFirstByAtividadeIdAndStatusOrderByDataHoraAscIdAsc(2L, LISTA_ESPERA)
                .orElseThrow();

        assertThat(primeira.getParticipante().getId()).isEqualTo(1L);
    }

    @Test
    void detectaDuplicidadeApenasEmStatusAtivos() {
        salvar(1L, 2L, LocalDateTime.of(2026, 12, 1, 10, 0), CONFIRMADA);
        salvar(2L, 2L, LocalDateTime.of(2026, 12, 1, 10, 1), LISTA_ESPERA);
        salvar(3L, 2L, LocalDateTime.of(2026, 12, 1, 10, 2), CANCELADA);

        List<StatusInscricao> ativos = List.of(CONFIRMADA, LISTA_ESPERA);

        assertThat(inscricoes.existsByParticipanteIdAndAtividadeIdAndStatusIn(1L, 2L, ativos))
                .isTrue();
        assertThat(inscricoes.existsByParticipanteIdAndAtividadeIdAndStatusIn(2L, 2L, ativos))
                .isTrue();
        assertThat(inscricoes.existsByParticipanteIdAndAtividadeIdAndStatusIn(3L, 2L, ativos))
                .isFalse();
    }
}
