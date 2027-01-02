# Handoff — Be Healthy (fork do OpenVitals)

Documento para retomar o trabalho numa sessão nova. Leia junto com `AGENTS.md` (regras do repositório, que valem sempre).

## 1. O que é o projeto

- Fork pessoal do OpenVitals (Android, Kotlin, Compose, Hilt, Health Connect), renomeado para **Be Healthy**.
- Objetivo do usuário: um app no estilo WHOOP para a pulseira **Amazfit Helio Strap**. O Zepp grava os dados no Health Connect e o Be Healthy lê de lá.
- Uso pessoal, sem divulgação. Mesmo assim, o visual é **original**: sem nome, logo, botão "W", termos ou textos do WHOOP. A estrutura e as interações podem seguir o app.
- Idiomas: só inglês e português do Brasil.
- O usuário fala português. Responda em pt-BR.
- Preferência dele: "Não precisa da minha aprovação pra fazer as coisas, só faça".

## 2. Repositório e regras de git

- Repo: `felipeportnoi/OpenVitals`. Branch de trabalho: `claude/elegant-hawking-l31q74` (muda a cada sessão). Faça push **só** nesse branch e **não** abra PR sem pedido.
- Mensagens de commit terminam com:
  ```
  Co-Authored-By: Claude Opus 5.6 <noreply@anthropic.com>
  Claude-Session: <link da sessão atual>
  ```
- O e-mail do usuário é privado: não use em lugar nenhum.
- `fork-signing/` (chave `fork-release.p12` e senha) **nunca** vai para o git. Ela está em `.git/info/exclude` só no container antigo. Numa sessão nova essa pasta não existe, e não é necessária: o CI assina com os secrets do repositório (`FORK_KEYSTORE_BASE64`, `FORK_KEYSTORE_PASSWORD`, `FORK_KEY_ALIAS`).
- Os submódulos `health-calculations/` e `openlink/` não podem receber push. As fórmulas do fork ficam em `:domain`, em `domain/daily` (veja `AGENTS.md`).

## 3. Build e verificação

```bash
export ANDROID_HOME=/opt/android-sdk
./gradlew verifyCiUnitTest verifyTranslations :app:lintCi :domain:lintCi verifyCiPreflight -q --continue --max-workers=2
python3 scripts/verify-translations.py
```

- A memória é curta. Dois gradles em paralelo, ou um subagente compilando junto, já derrubaram o daemon. Use `--max-workers=1` ou `2`.
- Rode a suíte inteira antes de cada push. Todos os commits até agora passaram com EXIT=0.
- Toda string nova vai para `values/` e `values-pt/` (pt-BR: você, tela, arquivo, salvar, celular).
- Room está na versão 31. Uma entidade nova exige `MIGRATION_31_32`.
- O limite de arquivo é de 800 linhas e o de função é de 150 (testes ratchet).

## 4. Como sai um APK

- Cada push no branch dispara `.github/workflows/fork-apk.yml`, que roda os testes e o lint e só então publica uma release `fork-<N>` com o APK assinado. O usuário instala por cima.
- A release só vira a "latest" (a que o Obtainium segue) se o commit contém o da latest atual. Senão sai como prerelease. Para forçar, rode o workflow à mão.
- Último APK publicado: **fork-26**, do commit `533cca8`.
- Para listar as releases: `gh api 'repos/felipeportnoi/OpenVitals/releases?per_page=30'`. A ordem não é cronológica, então filtre por `target_commitish`.
- O GraphQL está bloqueado, então `gh release download` não funciona. Para baixar um asset: `gh api repos/felipeportnoi/OpenVitals/releases/assets/<id> -H "Accept: application/octet-stream" > arquivo`.

## 5. O que já está no app (commits do fork)

| Commit | O quê |
|---|---|
| 7b1c120 / 367a6ef | Aba Hoje: anéis de recuperação, esforço e sono (`features/today/`, fórmulas em `domain/daily`) |
| 2ee895e | Workflow fork-apk |
| 9b92cee | Tendências (`features/trends/`) |
| 761b3ee | Só EN + pt-BR |
| 7139c0e / 5e8c4a3 | Diário de hábitos × recuperação do dia seguinte (`features/journal/`) |
| 17c4c19 | Estatísticas (`features/stats/`) |
| 7214a20 | Normas populacionais: 5 níveis (Péssimo, Ruim, OK, Ótimo, Excelente), homem de 18–29 anos |
| dd83428 | Comida: "Colar do Claude" (`features/manualentry/food/FoodPasteDialog.kt`, parser `domain/.../insights/ClaudeMealParser.kt`) |
| 5dfaea2 | Abas de área: Sono, Coração, Atividade, Corpo (`features/areas/`), no máximo 4 cards cada |
| 5b9b948 | Renomeado para Be Healthy (só strings; applicationId e assinatura iguais) |
| 894ad8a | Cards de sono profundo + REM e regularidade |
| f66e1ba | Paletas de cor de destaque |
| a2bd228 | Card do Coach na aba Hoje |
| 3ee36fa | "Tela antes de dormir" automática pelo Acesso ao uso (≥ 30 min na hora antes de dormir) |
| ff84564 | FC máxima e zonas calculadas pelo ano de nascimento |

## 6. O protótipo (Claude Design)

- Artifact: slug `f6ddd002-aa72-4ccf-ba2a-a960bb4cf22d`. Abra em https://claude.ai/artifact/XV5b5XxsBCCKSp7fn26Ydr. Para clicar, use o modo Play: `#play-Main`.
- Arquivos do artifact: `project/Main.dc.html` e `project/canvas.json`. **Uma cópia está no repo** em `docs/design/prototype/`, com `themes.json` (os 6 temas).
- Para ler ou atualizar o artifact:
  - leia com `list_files` e `read_file`;
  - republique com `publish_files` (mode `patch`, `base_version` vindo de `get_artifact`);
  - a última versão publicada é `1797817893-7fac`. Confirme com `get_artifact` antes de publicar.
- Formato `.dc.html`:
  - marcação `<x-dc>` e `<helmet>`;
  - uma classe `Component extends DCLogic` com `renderVals()`;
  - holes apenas `{{a.b}}`, sem expressões; `<sc-if value=...>` e `<sc-for list as>`;
  - eventos em camelCase.
  - As cores do template viram variáveis CSS (`--bg --card --card2 --line --tx --tx2 --mut --accent --font --num`), aplicadas na div raiz por `{{themeVars}}`.
- Como testei:
  - extraí o script e rodei `renderVals()` no Node com um `DCLogic` falso, passando por todas as telas e modais;
  - para ver a tela: `/usr/bin/python3 -I /mnt/skills/examples/artifact-emulator/scripts/auto_look.py see --artifact <slug> --in /tmp/claude-tool-results`. Ele não clica dentro do protótipo, então só mostra a tela inicial.
- O que o protótipo tem:
  - **Início:** anéis Sono, Recuperação e Esforço, que ficam fixos no topo ao rolar a tela; Monitor de saúde e Monitor de estresse; "Meu dia" com as atividades; Sono desta noite com despertador; diário; "Meu plano"; painel personalizável; "Dados do Zepp de HH:MM · atualizar".
  - **Sono, Recuperação e Esforço detalhados:** comparação com a média de 30 dias e a faixa típica; cores verde, amarelo e vermelho; Ruim, Suficiente e Ideal; tendências semanais.
  - **Tela de tendência por métrica:** períodos S, M e 6M, média, variação em %, faixa típica e detalhamento.
  - **Explicações (ⓘ) de cada métrica,** com destaque para a diferença entre desempenho e consistência do sono.
  - **Atividade:** zonas, cardio × muscular e estatísticas.
  - **Botão +:** escolher atividade, adicionar atividade e iniciar ao vivo com meta de esforço.
  - **Diário:** pergunta do dia, controle deslizante, notas, catálogo de hábitos e tela de sucesso.
  - **Monitor de estresse** com respiração guiada.
  - **Saúde:** só os sinais da noite contra a faixa típica.
  - **Comida:**
    - calorias, macros e análise do dia comparada com a hora do celular;
    - refeições **por horário do sistema**, sem café, almoço ou jantar fixos;
    - registro **só pelo "Colar do Claude"**, no mesmo formato do app: `- Arroz branco (150 g) | 195 kcal | P 4 g | C 42 g | G 0,5 g`.
  - **Aba Mais:** 6 temas (Padrão, OLED, Noturno, Suave, Esportivo, Editorial).
  - **Coach:** chat com regras.
  - Abas: Início, Comida, Saúde, Mais, e o botão do Coach.
- O usuário pediu para **tirar**:
  - a Comunidade;
  - a idade biológica, o ritmo de envelhecimento e a Longevidade;
  - o cartão de exames;
  - a tabela de alimentos;
  - as refeições com horário fixo.
- Ficou fora a comparação de 5 níveis contra a população, porque o WHOOP compara com a média da própria pessoa. Só volte com ela se ele pedir.
- **Não há tema claro.** O amarelo e o verde fixos dos anéis não têm contraste em fundo branco. Para ter um, essas cores precisam escurecer nesse tema.

## 7. Descobertas técnicas desta sessão

- **FC ao vivo da Helio Strap: já funciona.**
  - O Zepp tem "Transmissão da frequência cardíaca", que aceita no máximo 2 aparelhos ao mesmo tempo.
  - O app já lê o sensor BLE padrão (`sensors/ble/BleUuids.kt`, serviço 0x180D).
  - Para parear: Configurações → Sensores e dispositivos → Adicionar sensor.
  - O usuário testou e funcionou.
  - No Início, com a leitura direta ligada e o Zepp parado, o app pede os batimentos direto à pulseira, sem a transmissão (`StrapLiveHeartRate`). O usuário autorizou só esses pedidos: começar (04 01, 03 01), continuar (04 02) e parar (04 00, 03 00). Ele confirmou na pulseira.
  - Pela mesma conexão, passos ao vivo; distância e calorias vêm junto, mas o usuário não quis vê-las no card (`StrapLiveSteps`, canal 0x0016). O usuário autorizou só: ligar os avisos (05 01), pedir os totais (03) e desligar (05 00), com o Início aberto. O total da pulseira pode vir errado em algumas versões; `LiveStepCount` confere com o histórico. Falta confirmar na pulseira.
- **Por que "Iniciar" fica cinza:** `activityRecordingStartEnabled` em `features/manualentry/activity/recording/ActivityRecordingSetupScreen.kt`. As causas são:
  - tipo com GPS esperando sinal preciso (a solução é a chave "Gravar sem GPS");
  - falta de permissão de escrita (`canWrite`);
  - tipo que exige um sensor que o celular não tem.
- **Caminho atual para iniciar um treino** (o "Iniciar cardio" fica na aba Início): Mais → "Todas as estatísticas" → "Resumo do dia" → "Iniciar treino". O widget "Iniciar atividade" também abre a gravação.
- **A rota de gravação aceita tipo:** `Screen.ActivityEntry.createRoute(mode = ActivityEntryMode.RECORD, activityTypeId = ...)`. O `ActivityEntryViewModel` pré-seleciona o tipo.
  - Os tipos estão em `features/manualentry/activity/ActivityEntryTypes.kt`.
  - **O tipo "Cardio" agora existe** (item 1 do backlog). O plano era um `timedActivity` com id `"cardio"` (sensor BLE, sem GPS) e `EXERCISE_TYPE_OTHER_WORKOUT` ou HIIT, mais strings novas em EN e pt-BR.
- **Strings em português de Portugal** sobrando em `values-pt` (exemplos: "fiáveis", "pode inserir" na gravação de atividade). Precisam ser corrigidas para pt-BR.
- **Atraso dos dados:**
  - o caminho é pulseira → Zepp → Health Connect → app; o atraso está no Zepp;
  - a "Cópia local" (`data/mirror/`, `features/settings/HealthMirrorCard.kt`) atualiza ao abrir o app e, com a permissão de leitura em segundo plano, também com o app fechado;
  - a VFC aparece no app (o usuário confirmou com a fork-18). **Não confirmado:** se SpO₂, respiração e temperatura também chegam ao Health Connect.
- **Ligar e desligar a transmissão automaticamente não dá.** Só o Zepp controla isso. A ideia viável é um atalho que abre o Zepp quando o sensor não aparece.
- **Novo (fora do app):** agora existe um conector **Zepp** no Claude, somente leitura (resumo diário, sono, FC, treinos, peso, métricas). Serve para um resumo diário pelo Claude. Não serve dentro do app, que não pode usar internet (regra do `AGENTS.md`).

## 8. Onde parou e próximos passos

O usuário chegou a dizer "vamos deixar o projeto por aqui, talvez eu só use o Zepp". Depois perguntou se a interface do app tinha sido atualizada (na época não: o visual do protótipo ainda não estava no app) e pediu este handoff para retomar.

Também personalizou a tela do Zepp no estilo WHOOP:
- anéis Sono, HybridCharge e Exaustão;
- cartões reordenados;
- métricas principais com VFC, FC em repouso, tempo de sono, regularidade, alvo de esforço, etc.

Backlog sugerido. Cada parte vira um push, ou seja, um APK `fork-N`:

1. **Feito: aba Hoje no estilo do protótipo.** Anéis de sono, recuperação e esforço, monitor de saúde e de estresse, Meu dia (panorama, atividades, sono desta noite, diário), Meu plano e Meu painel. Junto vieram "Iniciar cardio" (tipo Cardio, sem GPS), o motivo do botão Iniciar desabilitado, o atalho "Abrir Zepp" e a correção do português de Portugal. Escolhas que diferem do protótipo:
   - o anel de sono mostra a nota da noite; a recuperação lê essa nota; o panorama usa só horas vs. necessidade;
   - esforço, zonas e estresse no sono são comparados com 7 dias, e o resto com 30, porque ler todos os batimentos de um mês a cada abertura é pesado;
   - o estresse (0 a 3) usa só batimentos, sem VFC;
   - "Editar alarme" abre o relógio do celular; o app lê o próximo alarme, mas não cria um;
   - o tema escuro é o padrão, e o claro continua nas configurações.
2. **Feito: telas de Sono, Recuperação e Esforço, monitores de saúde e de estresse e tela de tendência,** em `features/rings/`. Escolhas que diferem do protótipo:
   - a tendência de 6 meses não existe para o que depende de todos os batimentos (esforço, zonas, estresse no sono);
   - as zonas são 2–3 e 4–5, porque a zona 1 começa perto do repouso;
   - "Ver todos os dados" leva à tela antiga da métrica, com os registros e as fontes;
   - a respiração guiada é a tela de meditação que o app já tinha.
3. **Feito: aba Comida por horário** (`features/food/`), com um formulário de título e macros como entrada (o "Colar do Claude" saiu), e as abas do protótipo: Início, Comida, Saúde e Mais. Escolhas que diferem do protótipo:
   - o que foi registrado em até 15 minutos conta como a mesma refeição;
   - as metas são as que o app já tinha; os macros são porcentagens das calorias que somam 100 (começam em 60/20/20), como no Zepp, com a chave "Incluir calorias do exercício" desligada de início;
   - a aba Saúde também leva às telas de Sono, Recuperação, Esforço e estresse e às antigas abas de área (que ainda têm a comparação de 5 níveis);
   - conquistas e configurações saíram da barra de cima e foram para a aba Mais;
   - a tela antiga de alimentos só abre pelo widget.
4. **Feito: os temas** (7 desde o visual novo, item 8) na aba Mais e em Configurações → Exibição, com as fontes dentro do app. Escolher um tema volta para o modo escuro e para a cor do próprio tema; a paleta de cores e os modos claro e AMOLED podem ser escolhidos depois, por cima.
5. **Feito: "Dados do Zepp de HH:MM · atualizar"** no topo da aba Início, com o horário do último registro do Zepp na cópia local. Sem registros do Zepp, mostra o do último app que gravou ("Dados de HH:MM"). Tocar busca dados novos no Health Connect; o que o Zepp ainda não gravou lá não aparece.

6. **Feito: Configurações → Exportar dados** (`features/dataexport/`): 7, 14 ou 30 dias, em .md ou .txt, com o resumo do período e depois dia a dia. Dia sem dado sai "sem dado", nunca zero. Ciclo, medicamentos e registros médicos não entram.
7. **Feito: "atualizar" mais rápido.** A tela lê o dia assim que as mudanças do Health Connect entram na cópia local; a manutenção da cópia (conferência diária, rotas, registros médicos, batimentos por minuto) continua por trás. No primeiro pedido do dia, em teste, são 9 leituras até a notícia em vez de 29. Se a manutenção de um pedido anterior ainda está rodando, o novo espera ela terminar.

8. **Feito: visual novo** (`DESIGN.md` na raiz): paleta petróleo como tema "Padrão", Barlow e Barlow Semi Condensed em cinco tamanhos, espaços de 4 a 32dp, e nos gráficos a faixa "seu normal", só o último dia em destaque, no máximo três marcas e um buraco nos dias sem dado. O "Padrão" antigo virou "Clássico"; quem tinha "Padrão" recebe o novo. As cores de status (bom, atenção, ruim) e os gráficos mudam em todos os temas. Na etapa 2, o Início manteve os três anéis (o usuário viu a versão com um número grande só e não gostou), com um arco fino do "seu normal" em cada um, uma dica só e linhas no lugar dos cards. Depois o usuário achou as linhas sem graça e pediu a estrutura da WHOOP: pílula do dia, anéis, dois monitores lado a lado, um card por bloco, a barra de anéis pequenos ao rolar e cores de status mais vivas. Ainda achou sem graça e, entre três versões, escolheu o topo inteiro na cor da recuperação do dia, com anéis brancos (`TodayHero.kt`, `DayTone`). As imagens de referência estão em `TodayVisualRegressionTest`.

9. **Feito: início rápido** no cartão de atividades do Início: "Treino de força" e "Cardio". O app não pede nota de esforço no fim do treino, e o usuário não quer isso.
10. **Primeira versão: ler a Helio Strap direto por Bluetooth,** sem o Zepp no meio (Configurações, Helio Strap), ao abrir o Início (no máximo a cada 5 min), a cada 15 min com ele aberto e ao tocar em "atualizar". O usuário confirmou no celular: uma noite inteira com o Zepp fechado. Lê passos, frequência cardíaca, sono, VFC, FC de repouso, oxigênio, respiração e treinos; calorias ainda não. Estresse (0 a 100), temperatura da pele por noite e bateria da pulseira também são lidos, mas só foram testados com pulseira simulada: falta comparar com o Zepp por duas ou três noites. Só leitura; a chave da pulseira fica no Keystore, fora de log, backup e exportação. A bateria da última leitura fica numa notificação fixa e silenciosa, que não conecta sozinha. Sem resposta, as tentativas ao abrir se espaçam (2, 4, 8 e 15 min).
11. **Feito: recuperação e esforço por uma fórmula aberta** (whoop-formulas, MIT; constantes em `domain/daily/ScoreConstants.kt`), a pedido do usuário. O sono não mudou. O que vale lembrar:
   - a recuperação ganhou pesos novos depois da fork-24, reajustados em 3.951 noites de 16 pessoas (exports públicos; erro médio de 4,4 fora do ajuste, segundo a pesquisa que os gerou, não conferido aqui); a regularidade do sono saiu da conta;
   - o esforço continua ajustado em uma pessoa. As duas são aproximações, não a fórmula oficial de ninguém; a tela diz isso sem citar marca;
   - decisões próprias: musculação soma 1,85 de carga por minuto, até 60 min por sessão (medido em 110 treinos de 2 pessoas; o teto é a parte menos certa); minuto sem batimento não soma nada;
   - FC máxima medida só vale quando passa da prevista pela idade; menos de 7 noites com VFC, só "Calibrando"; de 7 a 13, a nota e "Calibrando"; esforço só depois de 7 dias com FC em repouso;
   - nenhuma nota é gravada: tudo é recalculado ao abrir. Para voltar às notas da fork-23, reverta o commit da musculação, o fee5772 e o 145ad27, nessa ordem;
   - conferido com 13 noites reais do Zepp (só 6 com noites anteriores suficientes): a nota acompanha a VFC e cai em noite curta, sem nada quebrado, mas é pouco para julgar. O esforço não foi conferido com dados reais.

Pergunte ao usuário por qual parte começar, se ele não disser.
