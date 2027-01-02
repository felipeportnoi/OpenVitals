# UI de app fitness sem cara de IA

Regras de interface para o app. Coloque na raiz do projeto como `DESIGN.md` e cite no `CLAUDE.md`: "leia DESIGN.md antes de mexer em qualquer tela".

**[F]** = tem fonte (lista no fim). **[P]** = proposta de design, sem fonte; ajuste à vontade.

## 1. Tela inicial

- "Como estou hoje?" se responde com três anéis: sono, recuperação e esforço, com o "seu normal" num arco fino dentro de cada um. Decisão do usuário: um único número grande foi testado e recusado.
- A tela segue a estrutura do app da WHOOP, a pedido do usuário, que achou a versão em linhas sem graça: o dia numa pílula, os três anéis, VFC e estresse lado a lado com sua linha, os batimentos do dia (ao vivo com a tela aberta, quando há sensor), o monitor de saúde, "Meu dia" (atividades, sono desta noite, diário). "Meu plano" saiu a pedido do usuário. Nome, logo e textos são só nossos.
- O topo tem o mesmo fundo do resto do app, sem emenda. Como está o dia aparece na palavra da faixa, que é o título e leva a cor dela, com a dica logo abaixo, e nos anéis: cada um na sua cor, o da recuperação na cor da faixa. Decisão do usuário, que achou destoante o topo inteiro colorido.
- Ao rolar, os três anéis viram uma barra de anéis pequenos, no fundo da tela.
- Aba Estatísticas: cada número aparece uma vez só. "Em destaque" (os que o usuário escolhe) e depois quatro seções: Sono, Coração e recuperação, Atividade, Corpo e nutrição. Em Personalizar ele liga, desliga, destaca e arrasta; começa com poucos ligados. Um card por métrica, com ícone, nome e média à esquerda, número e palavra à direita (Excelente, Normal, Fique atento, Ruim; "Ainda sem comparação" quando não há com o que comparar). O lado direito do card leva um tom leve da cor da palavra. Pedido do usuário, que gosta desse retorno. O que não tem dados fica recolhido numa linha só no fim da página, e uma seção vazia some.
- No máximo uma dica.
- Três níveis: resumo → métrica → histórico. Gráfico detalhado só a partir do segundo. [F1, F2]
- Números e gráficos antes de qualquer texto de IA. [F3]

## 2. Dicas

- Uma dica por vez, ao lado da métrica que a gerou, com no máximo 2 frases. [P]
- Fórmula: número do usuário + comparação com o normal dele + uma ação. [P]
- Sem dado suficiente, não mostrar dica. [P]

Ruim: "Seu sono é importante para a recuperação! Continue assim! 💪"
Bom: "Você dormiu 5h40, 1h20 abaixo da sua média. Deite até 22h50 hoje."

## 3. Cor

Paleta de partida [P]. Contraste medido nas três superfícies.

| Papel | Cor | Menor contraste |
|---|---|---|
| Fundo | `#0F1B1E` | - |
| Superfície | `#17272B` | - |
| Superfície elevada | `#20343A` | - |
| Texto | `#E8EFEC` | 11,1:1 |
| Texto secundário | `#9DB0AE` | 5,7:1 |
| Destaque (só o que é tocável) | `#8FD3FF` | 8,0:1 |
| Faixa normal nos gráficos | `#6B8A90` | acima de 3:1 |
| Bom | `#19E62E` | 7,6:1 |
| Atenção | `#FFD23F` | 9,0:1 |
| Ruim | `#FF7468` | 4,9:1 |

- Cor de status só para status, sempre junto de ícone ou palavra. Cor nunca é o único sinal. [F4]
- Texto: 4,5:1 no mínimo. Texto grande e partes essenciais de gráficos: 3:1. [F4]
- Separar áreas pelo tom da superfície, não por borda e sombra. [F5]
- Cor dinâmica do Android desligada por padrão; pode ser uma opção. [P]
- Proibido: gradiente roxo/azul, brilho colorido, texto em gradiente, vidro fosco. [P]

## 4. Tipografia

- Fonte: Barlow; Barlow Semi Condensed nos números grandes. As duas têm acentos do português e números tabulares. [P]
- Ativar `fontFeatureSettings = "tnum"` em toda métrica, senão os números dançam ao atualizar. [P]
- No Compose, definir a fonte em cada `TextStyle`; `Typography` não tem fonte padrão única. [F5]
- Só 5 estilos [P]:

| Uso | Tamanho | Peso |
|---|---|---|
| Número principal | 72sp | 600 |
| Número secundário | 28sp | 600 |
| Título | 20sp | 600 |
| Corpo | 16sp | 400 |
| Rótulo | 13sp | 500 |

- Unidade ("bpm", "h") com cerca de 45% do tamanho do número. [P]

## 5. Espaço e forma

- Só 4, 8, 12, 16, 24 e 32dp. Espaço entre seções no mínimo o dobro do espaço dentro delas. [P]
- Card só quando o bloco inteiro é tocável; na tela inicial, cada bloco é um card. Nunca card dentro de card. [P]
- Três raios: 8dp (campos), 16dp (cards), total (botão principal). [P]
- Alinhar à esquerda; centralizar só o número principal. [P]
- Um único conjunto de ícones, com o mesmo traço. Nada de emoji como ícone. [F6]

## 6. Gráficos

- Mostrar a faixa normal do usuário ao fundo e destacar só o ponto de hoje. [P]
- Rótulo direto no gráfico em vez de legenda, quando couber. [F7]
- Sem rótulo girado e sem casa decimal inútil. [F7]
- No máximo 3 marcas no eixo vertical. [P]
- Anel só para meta com 100% real (passos, água) e para os três da tela inicial. Nunca para HRV ou frequência em repouso. [P]
- Dia sem dado é um buraco na linha, nunca zero. [P]

## 7. Estados e movimento

- Primeiros dias: "Noite 2 de 14: ainda aprendendo seu normal". [P]
- Métrica ausente: "—" e o motivo ("pulseira não sincronizou desde 8h"). [P]
- Tela vazia: dizer o que vai aparecer ali e dar um botão. [F6]
- Carregando: esqueleto com o formato do conteúdo, não spinner. [F6]
- Ao abrir, os dados se desenham uma vez: os anéis enchem, os números sobem junto e as linhas correm da esquerda para a direita, em até 1,2 s, com o maior trecho no começo. Voltar à tela não repete. Decisão do usuário, que achou a tela parada.
- O anel tocado cede e volta com mola. Mudou o valor, o anel vai do antigo ao novo.
- Nada em loop, nada de cards entrando em cascata, e tudo parado quando o Android está com as animações desligadas.
- Vibração só em registro confirmado e meta batida. [P]

## 8. Assinatura visual

Escolha **um** elemento próprio e deixe o resto quieto. Sugestão [P]: a faixa do "seu normal" vira a marca do app e aparece no número principal, nas linhas de métrica e nos gráficos, sempre com o mesmo desenho.

## 9. Prompt para o Claude Code

```
Leia DESIGN.md. Refaça só a tela inicial.
1. Antes de codar, descreva o layout em texto e aponte o que serviria
   para qualquer outro app. Troque essas partes.
2. Crie cores, fontes, espaços e raios como tokens. Nenhum valor solto na tela.
3. Implemente e tire screenshot no emulador com: dados completos,
   dados faltando e primeiro dia de uso.
4. Compare cada screenshot com DESIGN.md, liste as violações e corrija.
5. Remova um elemento decorativo antes de terminar.
Não mude lógica nem dados.
```

## Limites da pesquisa

- Os dados sobre cara de IA vêm de sites, não de apps, e sem grupo de comparação feito por humanos. Mostram que o padrão é comum, não que prova uso de IA.
- Os detalhes da WHOOP vêm de um blog de agência; os da Oura, da agência que fez o redesign.
- A crítica ao Google Health é de uma pessoa, em maio de 2026, e o app mudou depois.
- F6 vende uma ferramenta relacionada e é opinião.

## Fontes

- F1: [WHOOP Design Breakdown, 925 Studios](https://www.925studios.co/blog/whoop-design-breakdown)
- F2: [Oura App, Instrument](https://www.instrument.com/work/oura-app)
- F3: [Google Health, Android Authority](https://www.androidauthority.com/i-used-new-google-health-app-for-week-and-hate-it-3670318/)
- F4: [WCAG 2.2, W3C](https://www.w3.org/TR/WCAG22/)
- F5: [Material 3 no Compose, Android Developers](https://developer.android.com/develop/ui/compose/designsystems/material3)
- F6: [What Makes an App Look Vibe Coded, DEV](https://dev.to/alichherawalla/what-makes-an-app-look-vibe-coded-5142)
- F7: [Text in data visualizations, Datawrapper](https://www.datawrapper.de/blog/text-in-data-visualizations)
- Frequência dos padrões: [Adrian Krebs](https://www.adriankrebs.ch/blog/design-slop/) e [Gigazine](https://www.gigazine.net/gsc_news/en/20260423-design-slop)
