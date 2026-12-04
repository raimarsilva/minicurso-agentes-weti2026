package br.weti.inscricoes.dominio;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;

import java.time.LocalDateTime;

@Entity
public class Inscricao {

    @Id
    @GeneratedValue
    private Long id;

    @ManyToOne(optional = false)
    private Participante participante;

    @ManyToOne(optional = false)
    private Atividade atividade;

    private LocalDateTime dataHora;

    @Enumerated(EnumType.STRING)
    private StatusInscricao status;

    protected Inscricao() {
    }

    public Inscricao(Participante participante, Atividade atividade, LocalDateTime dataHora) {
        this.participante = participante;
        this.atividade = atividade;
        this.dataHora = dataHora;
        this.status = StatusInscricao.CONFIRMADA;
    }

    public void cancelar() {
        this.status = StatusInscricao.CANCELADA;
    }

    /**
     * Coloca a inscrição na lista de espera.
     */
    public void entrarNaListaEspera() {
        this.status = StatusInscricao.LISTA_ESPERA;
    }

    /**
     * Promove uma inscrição da lista de espera para confirmada.
     */
    public void promover() {
        this.status = StatusInscricao.CONFIRMADA;
    }

    public Long getId() { return id; }
    public Participante getParticipante() { return participante; }
    public Atividade getAtividade() { return atividade; }
    public LocalDateTime getDataHora() { return dataHora; }
    public StatusInscricao getStatus() { return status; }
}
