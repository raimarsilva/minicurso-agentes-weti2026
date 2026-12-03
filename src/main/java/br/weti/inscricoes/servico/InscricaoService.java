package br.weti.inscricoes.servico;

import br.weti.inscricoes.dominio.Atividade;
import br.weti.inscricoes.dominio.Inscricao;
import br.weti.inscricoes.dominio.Participante;
import br.weti.inscricoes.dominio.StatusInscricao;
import br.weti.inscricoes.dominio.TipoAtividade;
import br.weti.inscricoes.repositorio.AtividadeRepository;
import br.weti.inscricoes.repositorio.InscricaoRepository;
import br.weti.inscricoes.repositorio.ParticipanteRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class InscricaoService {

    private static final Logger log = LoggerFactory.getLogger(InscricaoService.class);

    private final InscricaoRepository inscricaoRepository;
    private final ParticipanteRepository participanteRepository;
    private final AtividadeRepository atividadeRepository;

    public InscricaoService(InscricaoRepository inscricaoRepository,
                            ParticipanteRepository participanteRepository,
                            AtividadeRepository atividadeRepository) {
        this.inscricaoRepository = inscricaoRepository;
        this.participanteRepository = participanteRepository;
        this.atividadeRepository = atividadeRepository;
    }

    /**
     * Inscreve um participante em uma atividade do evento.
     *
     * <p>Valida, nesta ordem: existência de participante e atividade, duplicidade de inscrição
     * confirmada, limite de 4 inscrições confirmadas, conflito de horário e disponibilidade de
     * vagas. Em caso de sucesso, persiste a inscrição com status
     * {@link StatusInscricao#CONFIRMADA}, calcula a carga horária apenas para a resposta e
     * simula o envio de e-mail no console.</p>
     *
     * <p><b>Comportamento atual:</b> a checagem de vagas só rejeita quando
     * {@code inscritos > vagas} (permite uma inscrição além da capacidade) e a checagem de
     * conflito só detecta atividade totalmente contida no novo intervalo. Ver AGENTS.md.</p>
     *
     * @param participanteId identificador do participante
     * @param atividadeId identificador da atividade
     * @return mapa com id, participante, atividade, status, cargaHoraria e vagasRestantes
     * @throws RecursoNaoEncontradoException se o participante ou a atividade não existir
     * @throws RegraNegocioException se já houver inscrição confirmada na atividade, se o limite
     *         de 4 inscrições tiver sido atingido, se houver conflito de horário ou se não houver vagas
     */
    @Transactional
    public Map<String, Object> inscrever(Long participanteId, Long atividadeId) {
        Participante p = participanteRepository.findById(participanteId).orElse(null);
        if (p == null) {
            throw new RecursoNaoEncontradoException("Participante " + participanteId + " não encontrado");
        }
        Atividade a = atividadeRepository.findById(atividadeId).orElse(null);
        if (a == null) {
            throw new RecursoNaoEncontradoException("Atividade " + atividadeId + " não encontrada");
        }

        List<Inscricao> doParticipante =
                inscricaoRepository.findByParticipanteIdAndStatus(p.getId(), StatusInscricao.CONFIRMADA);

        // não pode se inscrever duas vezes na mesma atividade
        for (Inscricao i : doParticipante) {
            if (i.getAtividade().getId().equals(a.getId())) {
                throw new RegraNegocioException("Participante já inscrito nesta atividade");
            }
        }

        // limite de inscrições por participante
        if (doParticipante.size() >= 4) {
            throw new RegraNegocioException("Limite de inscrições atingido");
        }

        // conflito de horário
        for (Inscricao i : doParticipante) {
            Atividade outra = i.getAtividade();
            if (outra.getInicio().isAfter(a.getInicio()) && outra.getFim().isBefore(a.getFim())) {
                throw new RegraNegocioException("Conflito de horário com a atividade " + outra.getTitulo());
            }
        }

        // vagas
        int inscritos = inscricaoRepository.findByAtividadeIdAndStatus(a.getId(), StatusInscricao.CONFIRMADA).size();
        if (inscritos > a.getVagas()) {
            throw new RegraNegocioException("Atividade lotada");
        }

        Inscricao inscricao = inscricaoRepository.save(new Inscricao(p, a, LocalDateTime.now()));

        // carga horária para o certificado
        double carga;
        if (a.getTipo() == TipoAtividade.MINICURSO) {
            carga = duracaoEmHoras(a);
        } else if (a.getTipo() == TipoAtividade.PALESTRA) {
            carga = 1;
        } else if (a.getTipo() == TipoAtividade.OFICINA) {
            carga = duracaoEmHoras(a) * 1.5;
        } else {
            carga = 0;
        }

        // notificação por e-mail (simulada)
        DateTimeFormatter f = DateTimeFormatter.ofPattern("dd/MM/yyyy 'às' HH:mm");
        String corpo = "Olá, " + p.getNome() + "!\n"
                + "Sua inscrição em \"" + a.getTitulo() + "\" foi confirmada.\n"
                + "Início: " + a.getInicio().format(f) + "\n"
                + "Carga horária: " + carga + "h\n"
                + "Equipe wETI";
        log.info("[EMAIL para {}]\n{}", p.getEmail(), corpo);

        Map<String, Object> resposta = new LinkedHashMap<>();
        resposta.put("id", inscricao.getId());
        resposta.put("participante", p.getNome());
        resposta.put("atividade", a.getTitulo());
        resposta.put("status", inscricao.getStatus().name());
        resposta.put("cargaHoraria", carga);
        resposta.put("vagasRestantes", a.getVagas() - inscritos - 1);
        return resposta;
    }

    /**
     * Cancela logicamente uma inscrição, mudando seu status para
     * {@link StatusInscricao#CANCELADA}. A linha não é removida e, como a contagem de vagas
     * considera apenas inscrições confirmadas, a vaga volta a ficar disponível. O e-mail de
     * cancelamento é simulado no console.
     *
     * @param inscricaoId identificador da inscrição
     * @throws RecursoNaoEncontradoException se a inscrição não existir
     * @throws RegraNegocioException se a inscrição já estiver cancelada
     */
    @Transactional
    public void cancelar(Long inscricaoId) {
        Inscricao inscricao = inscricaoRepository.findById(inscricaoId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Inscrição " + inscricaoId + " não encontrada"));
        if (inscricao.getStatus() == StatusInscricao.CANCELADA) {
            throw new RegraNegocioException("Inscrição já cancelada");
        }
        inscricao.cancelar();
        log.info("[EMAIL para {}]\nSua inscrição em \"{}\" foi cancelada.",
                inscricao.getParticipante().getEmail(),
                inscricao.getAtividade().getTitulo());
    }

    /**
     * Lista todas as inscrições de um participante, incluindo as canceladas.
     *
     * <p>Não valida a existência do participante: um id inexistente resulta em lista vazia. A
     * verificação que devolve 404 é feita pelo controller que chama este método.</p>
     *
     * @param participanteId identificador do participante
     * @return inscrições do participante (confirmadas e canceladas)
     */
    public List<Inscricao> listarDoParticipante(Long participanteId) {
        return inscricaoRepository.findByParticipanteId(participanteId);
    }

    /**
     * Calcula as vagas restantes de uma atividade como
     * {@code vagas - número de inscrições confirmadas}.
     *
     * <p>Como só conta inscrições {@link StatusInscricao#CONFIRMADA}, vagas de inscrições
     * canceladas são liberadas. No comportamento atual, valores negativos são possíveis quando há
     * overbooking.</p>
     *
     * @param a atividade consultada
     * @return número de vagas restantes (pode ser negativo no estado atual)
     */
    public int vagasRestantes(Atividade a) {
        return a.getVagas() - inscricaoRepository.findByAtividadeIdAndStatus(a.getId(), StatusInscricao.CONFIRMADA).size();
    }

    /**
     * Calcula a duração da atividade em horas.
     *
     * <p>Os horários do domínio são {@link LocalDateTime} (sem fuso). Para que o cálculo de
     * {@link Duration} seja correto em fusos com horário de verão, os valores são convertidos para
     * {@link java.time.ZonedDateTime} no fuso padrão da JVM antes da diferença.</p>
     *
     * @param a atividade cuja duração será calculada
     * @return duração em horas
     */
    private static double duracaoEmHoras(Atividade a) {
        ZoneId fuso = ZoneId.systemDefault();
        return Duration.between(a.getInicio().atZone(fuso), a.getFim().atZone(fuso)).toMinutes() / 60.0;
    }
}
