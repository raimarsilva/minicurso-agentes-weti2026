package br.weti.inscricoes.dominio;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class InscricaoTest {

    private final Evento evento = new Evento("wETI 2026", "Campus Central",
            LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 9));

    private final Atividade atividade = new Atividade(evento, "Oficina de Git", TipoAtividade.OFICINA,
            LocalDateTime.of(2026, 12, 8, 9, 0), LocalDateTime.of(2026, 12, 8, 12, 0), 2);

    private final Participante participante = new Participante("Ana Souza", "ana@exemplo.com", "UFX");

    @Test
    void criaInscricaoConfirmadaPorPadrao() {
        Inscricao inscricao = new Inscricao(participante, atividade, LocalDateTime.now());

        assertThat(inscricao.getStatus()).isEqualTo(StatusInscricao.CONFIRMADA);
    }

    @Test
    void entrarNaListaEsperaMudaStatus() {
        Inscricao inscricao = new Inscricao(participante, atividade, LocalDateTime.now());

        inscricao.entrarNaListaEspera();

        assertThat(inscricao.getStatus()).isEqualTo(StatusInscricao.LISTA_ESPERA);
    }

    @Test
    void promoverMudaStatusDaEsperaParaConfirmada() {
        Inscricao inscricao = new Inscricao(participante, atividade, LocalDateTime.now());
        inscricao.entrarNaListaEspera();

        inscricao.promover();

        assertThat(inscricao.getStatus()).isEqualTo(StatusInscricao.CONFIRMADA);
    }
}
