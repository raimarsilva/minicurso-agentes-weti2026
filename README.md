# Minicurso: Agentes de Codificação — wETI 2026

Minicurso prático (4h) sobre o uso de agentes de IA no desenvolvimento de software: entender um
projeto desconhecido, documentar, corrigir bugs com testes, implementar funcionalidades, refatorar,
revisar código e automatizar tarefas — sempre com atenção aos **cuidados** que essas ferramentas exigem.

Você vai trabalhar com o **[OpenCode](https://opencode.ai)**, um agente de codificação de terminal,
usando **modelos gratuitos**, sobre uma pequena API Java: o **`inscricoes-weti`**.

## Antes de começar

1. Siga o [SETUP.md](SETUP.md) (Java 21, git, OpenCode e um provedor de modelo gratuito).
2. Faça um **fork** deste repositório na sua conta do GitHub e clone o **seu fork**:
   ```bash
   git clone https://github.com/<seu-usuario>/minicurso-agentes-weti2026.git
   cd minicurso-agentes-weti2026
   ./mvnw test
   ```
3. Comece pelo [Roteiro 00 — Setup](roteiros/00-setup.md).

## Roteiros

| # | Roteiro | Tempo | Branch de partida |
|---|---|---|---|
| 00 | [Setup e primeiro contato](roteiros/00-setup.md) | 15 min | `main` |
| 01 | [Explorar e documentar](roteiros/01-explorar-documentar.md) | 35 min | `roteiro-01` (= `main`) |
| 02 | [Bugs e testes](roteiros/02-bugs-testes.md) | 40 min | `roteiro-02` |
| 03 | [Nova funcionalidade: lista de espera](roteiros/03-feature.md) | 40 min | `roteiro-03` |
| 04 | [Refatoração](roteiros/04-refatoracao.md) | 25 min | `roteiro-04` |
| 05 | [Revisão e automação](roteiros/05-revisao-automacao.md) | 30 min | `roteiro-05` |
| 06 | [Cuidados no uso de agentes](roteiros/06-cuidados.md) | 10 min | `roteiro-06` |

Cada roteiro tem passos básicos (todos fazem) e um **🚀 Desafio extra** para quem terminar antes.

## Ficou para trás? Use os checkpoints

Cada roteiro começa de uma branch que já contém a solução dos roteiros anteriores. Se você não
terminou um roteiro, não tem problema: guarde seu trabalho e pule para o próximo ponto de partida.

```bash
git add -A && git commit -m "meu trabalho no roteiro 02"   # opcional: guarda o que você fez
git switch roteiro-03
```

A branch `gabarito` contém uma solução de referência para todos os roteiros (um commit por roteiro).
Compare com a sua: `git diff roteiro-03 gabarito -- src/`. Lembre-se: a solução do agente pode ser
diferente e ainda assim correta — **os testes são o critério**.

## O projeto `inscricoes-weti`

API REST de inscrições em atividades de um evento. Spring Boot 3, Java 21, H2 em memória.

```bash
./mvnw spring-boot:run          # sobe em http://localhost:8080
curl localhost:8080/api/eventos/1/atividades
curl -X POST localhost:8080/api/inscricoes -H 'Content-Type: application/json' \
     -d '{"participanteId": 1, "atividadeId": 3}'
```

| Método | Caminho | Descrição |
|---|---|---|
| GET | `/api/eventos` | lista eventos |
| GET | `/api/eventos/{id}/atividades` | atividades do evento, com vagas restantes |
| POST | `/api/participantes` | cadastra participante (`nome`, `email`, `instituicao`) |
| GET | `/api/participantes/{id}/inscricoes` | inscrições do participante |
| GET | `/api/atividades/{id}/lista-espera` | fila de espera da atividade, em ordem de chegada |
| POST | `/api/inscricoes` | inscreve (`participanteId`, `atividadeId`); sem vaga entra em lista de espera |
| DELETE | `/api/inscricoes/{id}` | cancela; se era confirmada, promove a próxima da fila |

> O código tem **problemas de propósito** — bugs, dívida técnica e falta de testes e documentação.
> Encontrá-los e resolvê-los com a ajuda do agente é o objetivo dos roteiros.

## Para instrutores

Materiais em [`instrutor/`](instrutor/): cronograma minuto a minuto, preparação do laboratório,
slides (Marp) e o script que recria as branches de checkpoint.
