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
     * <p>Valida, nesta ordem: existência de participante e atividade; duplicidade de inscrição
     * ativa (confirmada ou em lista de espera); limite de 4 inscrições confirmadas; conflito de
     * horário com atividades confirmadas. Havendo vaga, a inscrição é criada como
     * {@link StatusInscricao#CONFIRMADA}; caso contrário, entra em
     * {@link StatusInscricao#LISTA_ESPERA}. A carga horária é calculada apenas para a resposta e
     * o envio de e-mail é simulado no log.</p>
     *
     * <p>As validações de limite e de horário consideram somente inscrições confirmadas; a lista
     * de espera não conta para nenhuma delas.</p>
     *
     * @param participanteId identificador do participante
     * @param atividadeId identificador da atividade
     * @return mapa com id, participante, atividade, status, cargaHoraria, vagasRestantes e
     *         posicaoNaFila ({@code null} quando a inscrição é confirmada)
     * @throws RecursoNaoEncontradoException se o participante ou a atividade não existir
     * @throws RegraNegocioException se já houver inscrição ativa na atividade, se o limite de 4
     *         inscrições confirmadas tiver sido atingido ou se houver conflito de horário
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

        // não pode se inscrever duas vezes na mesma atividade (confirmado ou em espera)
        boolean jaInscrito = inscricaoRepository.existsByParticipanteIdAndAtividadeIdAndStatusIn(
                p.getId(), a.getId(),
                List.of(StatusInscricao.CONFIRMADA, StatusInscricao.LISTA_ESPERA));
        if (jaInscrito) {
            throw new RegraNegocioException("Participante já inscrito nesta atividade");
        }

        List<Inscricao> doParticipante =
                inscricaoRepository.findByParticipanteIdAndStatus(p.getId(), StatusInscricao.CONFIRMADA);

        // limite de inscrições por participante (só confirmadas)
        if (doParticipante.size() >= 4) {
            throw new RegraNegocioException("Limite de inscrições atingido");
        }

        // conflito de horário (só confirmadas)
        for (Inscricao i : doParticipante) {
            Atividade outra = i.getAtividade();
            if (outra.getInicio().isAfter(a.getInicio()) && outra.getFim().isBefore(a.getFim())) {
                throw new RegraNegocioException("Conflito de horário com a atividade " + outra.getTitulo());
            }
        }

        // vagas: sem vaga, entra na lista de espera
        int inscritos = inscricaoRepository.findByAtividadeIdAndStatus(a.getId(), StatusInscricao.CONFIRMADA).size();
        boolean lotada = inscritos >= a.getVagas();
        int posicaoNaFila = 0;
        Inscricao inscricao = new Inscricao(p, a, LocalDateTime.now());
        if (lotada) {
            posicaoNaFila = (int) inscricaoRepository.countByAtividadeIdAndStatus(
                    a.getId(), StatusInscricao.LISTA_ESPERA) + 1;
            inscricao.entrarNaListaEspera();
        }
        inscricao = inscricaoRepository.save(inscricao);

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
        String corpo;
        if (lotada) {
            corpo = "Olá, " + p.getNome() + "!\n"
                    + "Você entrou na lista de espera de \"" + a.getTitulo() + "\".\n"
                    + "Posição na fila: " + posicaoNaFila + "\n"
                    + "Equipe wETI";
        } else {
            corpo = "Olá, " + p.getNome() + "!\n"
                    + "Sua inscrição em \"" + a.getTitulo() + "\" foi confirmada.\n"
                    + "Início: " + a.getInicio().format(f) + "\n"
                    + "Carga horária: " + carga + "h\n"
                    + "Equipe wETI";
        }
        log.info("[EMAIL para {}]\n{}", p.getEmail(), corpo);

        Map<String, Object> resposta = new LinkedHashMap<>();
        resposta.put("id", inscricao.getId());
        resposta.put("participante", p.getNome());
        resposta.put("atividade", a.getTitulo());
        resposta.put("status", inscricao.getStatus().name());
        resposta.put("cargaHoraria", carga);
        resposta.put("vagasRestantes", a.getVagas() - inscritos - (lotada ? 0 : 1));
        resposta.put("posicaoNaFila", lotada ? posicaoNaFila : null);
        return resposta;
    }

    /**
     * Cancela logicamente uma inscrição, mudando seu status para
     * {@link StatusInscricao#CANCELADA}. A linha não é removida e, como a contagem de vagas
     * considera apenas inscrições confirmadas, a vaga volta a ficar disponível.
     *
     * <p>Se a inscrição cancelada era {@link StatusInscricao#CONFIRMADA}, a inscrição em
     * {@link StatusInscricao#LISTA_ESPERA} mais antiga da mesma atividade é promovida
     * automaticamente para confirmada e o participante é notificado (e-mail simulado no log).
     * Cancelar uma inscrição em lista de espera não promove ninguém. Na promoção, as regras de
     * limite e de conflito de horário não são revalidadas.</p>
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

        boolean eraConfirmada = inscricao.getStatus() == StatusInscricao.CONFIRMADA;
        Atividade atividade = inscricao.getAtividade();
        inscricao.cancelar();
        log.info("[EMAIL para {}]\nSua inscrição em \"{}\" foi cancelada.",
                inscricao.getParticipante().getEmail(),
                atividade.getTitulo());

        if (eraConfirmada) {
            inscricaoRepository
                    .findFirstByAtividadeIdAndStatusOrderByDataHoraAscIdAsc(
                            atividade.getId(), StatusInscricao.LISTA_ESPERA)
                    .ifPresent(promovida -> {
                        promovida.promover();
                        log.info("[EMAIL para {}]\nSua inscrição em \"{}\" foi confirmada "
                                        + "(promovida da lista de espera).",
                                promovida.getParticipante().getEmail(),
                                atividade.getTitulo());
                    });
        }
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
     * Lista as inscrições em lista de espera de uma atividade, em ordem de chegada.
     *
     * @param atividadeId identificador da atividade
     * @return inscrições em espera ordenadas por {@code dataHora} e, em empate, por id
     * @throws RecursoNaoEncontradoException se a atividade não existir
     */
    public List<Inscricao> listaEspera(Long atividadeId) {
        if (!atividadeRepository.existsById(atividadeId)) {
            throw new RecursoNaoEncontradoException("Atividade " + atividadeId + " não encontrada");
        }
        return inscricaoRepository.findByAtividadeIdAndStatusOrderByDataHoraAscIdAsc(
                atividadeId, StatusInscricao.LISTA_ESPERA);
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
