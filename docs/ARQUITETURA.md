# Arquitetura — inscricoes-weti

API REST de inscrições em atividades de evento. Spring Boot 3.5 + Java 21 + Spring Data JPA,
com H2 em memória. O projeto é material didático: há bugs e dívida técnica intencionais (ver
[`AGENTS.md`](../AGENTS.md)).

## Camadas

```
HTTP ──► web (controllers + ErroHandler)
          │
          ▼
        servico (regras de negócio, @Transactional)
          │
          ▼
        repositorio (Spring Data JPA)
          │
          ▼
        H2 em memória (ddl-auto=create-drop)
```

`dominio` atravessa todas as camadas (entidades e enums). Não há camada de DTO própria: os
controllers expõem entidades e usam `record`s aninhados para entrada/saída simples.

| Pacote | Responsabilidade | Principais classes |
|---|---|---|
| `web` | rotas REST, validação de payload, tradução de exceções em status HTTP | `EventoController`, `AtividadeController`, `ParticipanteController`, `InscricaoController`, `ErroHandler` |
| `servico` | regras de negócio e transações | `InscricaoService`, `ParticipanteService` |
| `repositorio` | consultas derivadas do Spring Data | `EventoRepository`, `AtividadeRepository`, `ParticipanteRepository`, `InscricaoRepository` |
| `dominio` | modelo JPA e enums | `Evento`, `Atividade`, `Participante`, `Inscricao`, `TipoAtividade`, `StatusInscricao` |
| raiz | bootstrap e seed | `InscricoesApplication`, `DadosIniciais` |

### Mapeamento controller → serviço → repositório

| Endpoint | Controller | Serviço | Repositórios usados |
|---|---|---|---|
| `GET /api/eventos` | `EventoController.listar` | — (acessa repositório direto) | `EventoRepository.findAll` |
| `GET /api/eventos/{id}/atividades` | `EventoController.atividades` | `InscricaoService.vagasRestantes` | `AtividadeRepository.findByEventoIdOrderByInicio`, `InscricaoRepository.findByAtividadeIdAndStatus` |
| `POST /api/participantes` | `ParticipanteController.cadastrar` | `ParticipanteService.cadastrar` | `ParticipanteRepository.findByEmail`, `save` |
| `GET /api/participantes/{id}` | `ParticipanteController.buscar` | `ParticipanteService.buscar` | `ParticipanteRepository.findById` |
| `GET /api/participantes/{id}/inscricoes` | `ParticipanteController.inscricoes` | `ParticipanteService.buscar` + `InscricaoService.listarDoParticipante` | `ParticipanteRepository.findById`, `InscricaoRepository.findByParticipanteId` |
| `GET /api/atividades/{id}/lista-espera` | `AtividadeController.listaEspera` | `InscricaoService.listaEspera` | `AtividadeRepository.existsById`, `InscricaoRepository.findByAtividadeIdAndStatusOrderByDataHoraAscIdAsc` |
| `POST /api/inscricoes` | `InscricaoController.inscrever` | `InscricaoService.inscrever` | `ParticipanteRepository.findById`, `AtividadeRepository.findById`, `InscricaoRepository.existsByParticipanteIdAndAtividadeIdAndStatusIn` / `findByParticipanteIdAndStatus` / `findByAtividadeIdAndStatus` / `countByAtividadeIdAndStatus` / `save` |
| `DELETE /api/inscricoes/{id}` | `InscricaoController.cancelar` | `InscricaoService.cancelar` | `InscricaoRepository.findById`, `findFirstByAtividadeIdAndStatusOrderByDataHoraAscIdAsc` (alteração via *dirty checking*) |

`EventoController` não tem serviço próprio: lista eventos e monta `AtividadeResposta` acessando os
repositórios diretamente. É a principal dívida de camadas do projeto.

## Modelo de domínio

```mermaid
classDiagram
    class Evento {
        +Long id
        +String nome
        +String local
        +LocalDate dataInicio
        +LocalDate dataFim
    }

    class Atividade {
        +Long id
        +String titulo
        +TipoAtividade tipo
        +LocalDateTime inicio
        +LocalDateTime fim
        +int vagas
    }

    class Participante {
        +Long id
        +String nome
        +String email
        +String instituicao
    }

    class Inscricao {
        +Long id
        +LocalDateTime dataHora
        +StatusInscricao status
        +cancelar()
        +entrarNaListaEspera()
        +promover()
    }

    class TipoAtividade {
        <<enumeration>>
        MINICURSO
        PALESTRA
        OFICINA
    }

    class StatusInscricao {
        <<enumeration>>
        CONFIRMADA
        LISTA_ESPERA
        CANCELADA
    }

    Evento "1" --> "0..*" Atividade : possui
    Participante "1" --> "0..*" Inscricao : faz
    Atividade "1" --> "0..*" Inscricao : recebe
    Atividade --> TipoAtividade
    Inscricao --> StatusInscricao
```

- `Inscricao` é a associação N:N entre `Participante` e `Atividade`; o cancelamento é **lógico**
  (`status = CANCELADA`), sem `DELETE`. Uma atividade lotada gera inscrições `LISTA_ESPERA`, que
  podem ser promovidas a `CONFIRMADA`.
- Entidades não têm setters: estado muda por métodos de negócio (`Inscricao.cancelar()`,
  `entrarNaListaEspera()`, `promover()`).
- `Atividade.evento` usa `@JsonIgnore` para não serializar o evento de volta (evita ciclo).
- `Participante.email` é `unique`, mas a unicidade é case-sensitive no H2.

## Fluxo: `POST /api/inscricoes`

1. `InscricaoController.inscrever` valida o record `NovaInscricao` (`participanteId`, `atividadeId`).
2. `InscricaoService.inscrever` (`@Transactional`) verifica, nesta ordem:
   participante/atividade existem → sem duplicidade ativa (confirmada ou em espera) → limite de 4
   confirmadas → conflito de horário com confirmadas → vagas.
3. Se `inscritos >= vagas`, persiste a `Inscricao` como `LISTA_ESPERA`; senão, como `CONFIRMADA`.
4. Calcula a carga horária **só para a resposta** e imprime o e-mail simulado no console.
5. Devolve `201` com
   `{id, participante, atividade, status, cargaHoraria, vagasRestantes, posicaoNaFila}`;
   `posicaoNaFila` é `null` quando a inscrição é confirmada.

```mermaid
sequenceDiagram
    actor Cliente
    participant C as InscricaoController
    participant S as InscricaoService
    participant PR as ParticipanteRepository
    participant AR as AtividadeRepository
    participant IR as InscricaoRepository
    participant DB as H2

    Cliente->>C: POST /api/inscricoes {participanteId, atividadeId}
    C->>C: @Valid NovaInscricao
    C->>S: inscrever(participanteId, atividadeId)
    Note over S: @Transactional (início)
    S->>PR: findById(participanteId)
    PR-->>S: Participante (vazio → 404)
    S->>AR: findById(atividadeId)
    AR-->>S: Atividade (vazio → 404)
    S->>IR: findByParticipanteIdAndStatus(id, CONFIRMADA)
    IR-->>S: inscrições confirmadas
    S->>IR: existsBy...StatusIn(id, atividadeId, CONFIRMADA, LISTA_ESPERA)
    IR-->>S: já inscrito?
    S->>S: duplicidade ativa, limite de 4, conflito de horário
    S->>IR: findByAtividadeIdAndStatus(atividadeId, CONFIRMADA)
    IR-->>S: total de inscritos
    S->>S: vagas: inscritos >= vagas?
    S->>IR: save(new Inscricao(...)) + entrarNaListaEspera() quando lotada
    IR->>DB: INSERT
    S->>S: calcula carga horária + e-mail simulado
    S-->>C: Map(id, participante, atividade, status, cargaHoraria, vagasRestantes, posicaoNaFila)
    C-->>Cliente: 201 Created
    Note over S: RecursoNaoEncontradoException → 404<br/>RegraNegocioException → 422
```

`DELETE /api/inscricoes/{id}` marca `CANCELADA`. Se a inscrição era `CONFIRMADA`, a espera mais
antiga da atividade é promovida para `CONFIRMADA` e notificada; cancelar uma `LISTA_ESPERA` não
promove ninguém. Como a contagem de vagas considera somente `CONFIRMADA`, a vaga é liberada
imediatamente.

## API

| Método | Caminho | Sucesso | Observações |
|---|---|---|---|
| GET | `/api/eventos` | 200 | todos os eventos |
| GET | `/api/eventos/{id}/atividades` | 200 | ordenado por início; inclui `vagasRestantes`; evento inexistente → lista vazia |
| POST | `/api/participantes` | 201 | `{nome, email, instituicao}`; e-mail duplicado → 422 |
| GET | `/api/participantes/{id}` | 200 | 404 se não existir |
| GET | `/api/participantes/{id}/inscricoes` | 200 | inclui canceladas; 404 se participante não existir |
| GET | `/api/atividades/{id}/lista-espera` | 200 | fila em ordem de chegada: `{posicao, participanteId, nome, dataHora}`; 404 se a atividade não existir; sem fila → `[]` |
| POST | `/api/inscricoes` | 201 | `{participanteId, atividadeId}`; sem vaga → `CONFIRMADA`/`LISTA_ESPERA` + `posicaoNaFila`; regra de negócio → 422 |
| DELETE | `/api/inscricoes/{id}` | 204 | 404 se não existir; 422 se já cancelada; cancelar `CONFIRMADA` promove a espera mais antiga |

Erros: `RecursoNaoEncontradoException` → **404**, `RegraNegocioException` → **422** (ambos via
`ProblemDetail`). Falhas de `@Valid` usam o padrão do Spring (**400**), sem customização.

## Carga horária

Calculada em memória (não persistida):

| Tipo | Regra |
|---|---|
| `MINICURSO` | duração em horas |
| `PALESTRA` | 1 hora (independente da duração) |
| `OFICINA` | duração × 1,5 |

## Dados de exemplo

`DadosIniciais` roda a cada inicialização, então os IDs são estáveis:

| ID | Atividade | Tipo | Horário | Vagas |
|---|---|---|---|---|
| 1 | Abertura | PALESTRA | 07/12 19:00–20:00 | 200 |
| 2 | Oficina de Git | OFICINA | 08/12 09:00–12:00 | 2 |
| 3 | Agentes de Codificação | MINICURSO | 08/12 13:00–17:00 | 30 |
| 4 | Segurança em APIs REST | PALESTRA | 08/12 14:00–15:00 | 100 |
| 5 | Kotlin para quem já sabe Java | MINICURSO | 09/12 08:00–12:00 | 25 |

Evento 1: wETI 2026, Campus Central, 07–09/12/2026. Participantes 1–3: Ana Souza, Bruno Lima,
Carla Dias.

## Concorrência

As validações de `inscrever` seguem o padrão *check-then-act*: leem o estado, decidem e só então
gravam, sem lock nem restrição no banco.

- Não há *unique constraint* em `(participante, atividade)` nem `@Version`/`@Lock` nas consultas
  de contagem.
- Duas requisições simultâneas podem, portanto, furar o limite de 4, criar inscrições duplicadas,
  ultrapassar as vagas ou promover duas inscrições da espera para a mesma vaga.
- O H2 em memória e a ausência de transações concorrentes nos testes escondem o problema: ele
  aparece sob carga real, não no `./mvnw test`.
- A correção exigiria constraint única + tratamento de violação, e/ou lock pessimista na
  atividade. Não é feita aqui porque o projeto é material didático (ver `AGENTS.md`).

## Limitações e pontos de atenção

- Sem paginação, autenticação, migrações ou persistência entre execuções.
- `EventoController` acessa repositórios diretamente: não existe `EventoService`.
- Controllers devolvem entidades JPA; `Inscricao` expõe participante e atividade aninhados.
- Sem constraint única em `(participante, atividade)` nem lock: regras podem ser furadas em
  concorrência (detalhes em [Concorrência](#concorrência)).
- E-mail é simulado com log (`Logger`/SLF4J); não há SMTP real no fluxo.
- `spring.jpa.open-in-view=false`: acesso a dados lazy fora de transação falharia.
- `application-dev.properties` contém credenciais fixas de exemplo — não replicar em código/testes.
- Bugs intencionais (horário e e-mail duplicado) estão detalhados no `AGENTS.md`.

## Comandos

```bash
./mvnw test
./mvnw spring-boot:run
curl localhost:8080/api/eventos/1/atividades
```
