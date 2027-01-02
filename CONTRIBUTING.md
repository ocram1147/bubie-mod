# Contribuindo com o Bubie

Bugs e sugestões vão nas [issues](https://github.com/ocram1147/bubie-mod/issues). Pull requests são bem-vindos; para
mudanças grandes, abra uma issue antes para combinar o caminho.

## Branches
| Branch | Minecraft | Loader | JDK |
|---|---|---|---|
| `main` | 1.21.1 | NeoForge | 21 |
| `mc-26.3` | 26.3 | NeoForge | 25 |
| `forge-1.20.1` | 1.20.1 | Forge | 17 |
| `fabric-1.21.1` | 1.21.1 | Fabric | 21 |
| `fabric-26.3` | 26.3 | Fabric | 25 |
| `fabric-1.20.1` | 1.20.1 | Fabric | 17 |

Só a `main` (1.21.1 NeoForge) está ativa: todo desenvolvimento acontece nela, e os PRs vão contra ela. As outras
cinco recebem a 3.2.0 estável numa última rodada de port e depois ficam congeladas: os downloads continuam no ar e elas só
recebem correção de crash, perda de itens ou save corrompido.

Antes de qualquer versão sair, `tools/test-all.sh` compila e testa a `main` e deixa o jar em `build/test-all/jars`. Se
falhar, nada sai. Para corrigir uma branch congelada, passe o nome dela: `tools/test-all.sh forge-1.20.1`. `all` testa as seis.

## Regras do código
- **Nenhuma dependência obrigatória.** O Bubie roda em Minecraft vanilla. Jade, Base Blueprint, FTB Teams, FTB Chunks e
  cabos de FE são integrações opcionais, carregadas só se o mod estiver presente.
- **IA:** `GoalSelector` com a máquina de estados do `JobRunner`. Não migrar para `Brain`/`Behavior`.
- **Desempenho:** `PerfGameTests` precisa ficar abaixo de 150 µs por Bubie por tick.
- **Traduções:** toda chave nova entra nos 11 arquivos de `src/main/resources/assets/bubie/lang/` (`en_us`, `pt_br`,
  `es_es`, `es_mx`, `es_ar`, `es_cl`, `es_uy`, `es_ve`, `zh_cn`, `ru_ru`, `ja_jp`).
- **Testes:** comportamento novo vem com GameTest em `src/main/java/com/bubie/gametest/`.

## Antes de abrir o PR
```
./gradlew build runGameTestServer
```
Se a mudança mexe em tela, abra o jogo (`./gradlew runClient`) e confira cada tela que mudou: GameTest não pega layout.

## Versões
- Versionamento `MAJOR.MINOR.PATCH`. Funcionalidade nova sobe o `MINOR`; correção sobe o `PATCH`.
- No máximo uma versão por semana no CurseForge. Funcionalidade nova sai primeiro como beta (`X.Y.0-beta.N`) e vira
  versão estável depois de pelo menos 3 dias sem bug relevante.
- Fora desse ciclo só saem correções de crash, perda de itens ou save corrompido.
- A página do CurseForge vem de [CURSEFORGE.md](CURSEFORGE.md); a aparência e a paleta estão em
  [docs/DESIGN.md](docs/DESIGN.md).

## Licença
Ao contribuir, você concorda em licenciar sua contribuição sob a [MIT](LICENSE).
