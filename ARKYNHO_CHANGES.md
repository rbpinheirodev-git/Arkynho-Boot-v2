# Arkynho Boot — o que mudou

Projeto original: `Epic-Seven-Magic-shop-Auto-Refresh-FOR-ANDROID--4`
(itu's bot, Android port do secret-shop-helper, MIT).
Este pacote é o mesmo projeto, renomeado e com o gato animado integrado.

## 1. Nome: Itu's Boot -> Arkynho Boot
- Nome visível do app, título da tela principal, cabeçalho do painel flutuante,
  notificações e todas as mensagens em 21 idiomas: `itu's bot` -> `Arkynho Boot`
  (116 ocorrências trocadas).
- **Não mudou:** o pacote / applicationId continua `com.secretshopcat`, o
  namespace, a versão (1.4) e toda a lógica do bot (refresh, compra, detecção).
  Isso foi de propósito: mudar o pacote quebraria atualizações e o serviço
  de acessibilidade já configurado no celular.
- O README mantém o crédito ao projeto original.

## 2. Gato animado integrado
- 24 frames novos em `app/src/main/res/drawable-nodpi/` (`cat_idle_01.png` etc.)
- 7 animações em `app/src/main/res/drawable/` (`cat_idle.xml` etc.)
- Ícone do launcher novo (`res/mipmap-xxhdpi/ic_launcher.png`, a partir do idle_01)
- Ícone de notificação novo (`cat.png`)
- `cat_a.png` = idle_01 (olhos abertos), `cat_b.png` = idle_02 (olhos fechados)
- Arquivo novo: `app/src/main/java/com/secretshopcat/CatMood.kt`
  É a tabela de comportamentos — edite esse arquivo para mudar qual animação
  toca em cada situação, e edite os XMLs para mudar frames, ordem e velocidade.

Comportamentos ligados no `OverlayService.kt`:
- Parado -> Idle | Rodando -> Walking
- Tocou no gato -> Happy (volta para Idle ou Walking)
- Comprou marca/medalha -> Happy (volta para Walking)
- LOOK -> Alert | Fim da execução com sucesso -> Excited | com erro -> Alert
- Parado 90s sem tocar -> Sleeping | Painel minimizado -> bolha dormindo
- Tela principal (`MainActivity.kt`): gato Idle animado no topo

## 3. O que NÃO foi testado aqui
Não há Android SDK / Gradle neste computador, então o APK não foi compilado
aqui. Verifiquei: todos os XMLs são válidos, todos os `@drawable/` referenciados
existem, e os arquivos Kotlin editados estão com chaves/parênteses balanceados
e sem referências ao código antigo do blink (`frameTick`, `catA`, `catB`).

## Como testar
1. Abra a pasta `Arkynho-Boot` no Android Studio.
2. Rode em um celular/emulador (Sync Gradle, Run).
3. Confira: nome "Arkynho Boot" na tela inicial e no painel, gato animado,
   toque no gato -> Happy, START -> Walking, compre algo -> Happy.
4. Se der erro de compilação, me mande o erro exato que eu corrijo.

## Arquivos principais alterados
- `app/src/main/AndroidManifest.xml` (label)
- `app/src/main/res/values/strings.xml` (descrição de acessibilidade)
- `app/src/main/java/com/secretshopcat/MainActivity.kt`
- `app/src/main/java/com/secretshopcat/OverlayService.kt`
- `app/src/main/java/com/secretshopcat/CatMood.kt` (novo)
- `app/src/main/java/com/secretshopcat/Lang*.kt` (nome em 21 idiomas)
- `README.md`, `settings.gradle.kts`, `.github/workflows/build-apk.yml`

---

## Atualização 2 — arquivos externos (Bot.kt, Capturer.kt, OverlayService.kt)

Arquivos recebidos em `secretshopcat_updated_files_2_pq5x.zip` e integrados em
08/12/2026. Verificação feita por diff contra o projeto original:

- **Bot.kt — sem conflito** (o Arkynho não tinha mexido nele): aplicado direto.
  - Humanização: `humanClick` / `humanDrag` / `humanPause` com jitter nos
    cliques e arrastos, pausas aleatórias entre ações.
  - Pausa programada: depois de gastar 1.000 skystones, descansa 30s a cada
    50 refreshes, +30s por intervalo, teto de 150s (`restBetweenCycles`, alterado de 240s em 08/12/2026 a pedido do Ronald).
  - Detecção responsiva da loja: `bestMatchResponsive` / `shopMatchScore`
    (região principal, depois fallback relativo e tela cheia, com escalas).
  - `limitReached` agora também para no limite de refreshes derivado das
    pedras (`limits.refreshes` já existia em `Config.kt`).
  - `look()` usa o score responsivo da loja.
  - Checado: `Random`, `BASE_W/BASE_H`, `SCALES`, `Vision.bestMatch` e
    `Match` existem; `end` só é usado como teste de nulo no loop, então
    retornar `"refreshes"` para o loop do mesmo jeito que `"stones"`/`"gold"`.
  - Detalhe: a mensagem de pausa usa `"%.1f".format`, que pode mostrar
    vírgula decimal no log em celular pt-BR — só cosmético.
- **Capturer.kt — sem conflito**: aplicado direto.
  - Correção de vazamento de `Mat`: `full`, `cropped`, `bgr`, `raw` e
    `rendered` agora são liberados (`release()`) com `try/catch` e `finally`.
  - Campos `raw` / `rendered` / `renderedRect` viraram `@Volatile`.
  - `capture()` agora devolve uma cópia (`clone()`), para ninguém corromper
    o frame em cache; `render()` e `centredRect()` com limites travados.
  - `autoFit` usa o novo `shopFitScore` (fallback responsivo).
- **OverlayService.kt — merge em 3 vias** (tinha mudanças dos dois lados):
  - Aplicado da atualização: remoção de imports não usados
    (`ObjectAnimator`, `ValueAnimator`, `LinearInterpolator`), remoção do
    `smallBtn` sem uso, e liberação de `Mat` no `look()` e no `saveShot()`.
  - Preservado do Arkynho: `CatMood.kt` / `catAnimator`, renome para
    Arkynho Boot, comportamentos (tap=Happy, Walking, Sleeping, etc.).
  - Verificado por diff: Arkynho final vs. arquivo recebido difere SÓ pelo
    CatAnimator e pelo renome — nenhuma mudança da atualização foi perdida
    e nenhuma mudança do Arkynho foi apagada.
  - Atenção: o arquivo recebido ainda tinha `itu's bot` em 3 lugares
    (era baseado no original); o renome foi reaplicado nesses pontos.
- Versão do app mantida em 1.4 / versionCode 5 — se quiser, suba no
  Android Studio antes de gerar o APK novo.

## Ajuste 08/12/2026 — teto da pausa

- `Bot.kt`: `restMaxSeconds` de 240s para **150s**. A escalada fica
  30s, 60s, 90s, 120s e depois 150s em todos os intervalos seguintes.
  A mensagem de log usa a variável, então já mostra o teto novo.

## Humanização — 08/12/2026 (3 melhorias)

1. **Pausas aleatórias:**
   - `Bot.kt`: o intervalo entre pausas de descanso agora é sorteado a
     cada vez, de 40 a 60 refreshes (antes: sempre 50 exatos). A primeira
     pausa cai perto das 1.000 pedras, com atraso aleatório de 0 a 20
     refreshes depois de cruzar o limite.
   - A duração virou faixa crescente em vez de degrau fixo: 30-60s,
     60-90s, 90-120s e depois 120-150s no teto.
   - Micro-pausas: a cada refresh há 4% de chance de uma pausa curta de
     5 a 15s, mesmo antes das 1.000 pedras (só quando não houve pausa
     de descanso naquele ciclo).
2. **Toque e rolagem variáveis:**
   - `BotAccessibilityService.tap` agora recebe a duração do toque;
     `humanClick` sorteia de 55 a 130ms a cada toque (antes: sempre 55ms).
   - `GameIO.drag` passou a receber duração em ms (o nível fixo
     `slowness` 140/420/700ms foi removido). `humanDrag` sorteia a
     duração: 150-400ms para voltar ao topo, 180-550ms para rolar.
   - `scrollDown`: em ~30% das rolagens o swipe é mais curto (termina
     80-250px antes do fim); a última tentativa é sempre completa, para
     garantir que o fim da lista seja alcançado.
3. **Hesitações e ordem de checagem:**
   - `maybeHesitate()`: 3% de chance de pausa de 0,8 a 2s antes de
     comprar e antes de dar refresh.
   - `buyWhatShowsUp`: em 30% das varreduras os itens são checados em
     ordem embaralhada em vez de sempre bookmark -> medalha.
- O modo "lento" (`settings.slow`) continua multiplicando as durações
  de rolagem por 1.6 e as esperas por 1.6, como antes.

## Atualização 3 — 09/12/2026 (v2.3, 16 ajustes do Ronald)

1. **Ícone travado:** o problema não era a arte — o `ImageView` do gato
   tinha uma imagem estática por cima da animação (o `src` cobre o
   `background` animado), então o gato parecia parado mesmo com o
   `WALKING` tocando. Removido o `setImageResource` do gato do painel
   e da bolha: agora só o `CatAnimator` desenha. Ícone novo do
   `icone_apk.jpg` (moldura dourada cortada, 192x192 em
   `mipmap-xxhdpi/ic_launcher.png`).
2. **Fundo:** a tela principal agora usa `papel_fundo.jpg` como fundo
   (`res/drawable-nodpi/bg_main.jpg`, escurecido ~45% para o texto
   continuar legível).
3. **Nomes:** `c1_title` virou "1. Arky flutuando sobre o jogo";
   acessibilidade virou "Patinhas do Arky (Acessibilidade)" no cartão
   e no `android:label` do serviço no `AndroidManifest.xml`; botão
   principal virou "Kyuu! Começar!".
4. **Ocultar não voltava:** o toque na bolha era descartado como
   arrasto porque o limite era só 4dp — o tremor do dedo já passava
   disso. `makeDraggable` agora julga o toque por tempo (< 600ms) e
   distância (<= 10dp), e `showPanel(true)` sempre remove e readiciona
   o painel. Bolha maior (56dp).
5. **Rolagem:** a caixa de opções agora fica dentro de um `ScrollView`
   com altura máxima de ~45% da tela, então nenhuma opção fica
   inalcançável.
6. **Botões do painel:** "iniciar" virou "Kyuu" e "olhar" virou
   "Visão do Arky" (traduções pt de `start` e `look`).
7. **Olhar fora da loja:** `look()` agora captura um frame e checa
   `Bot.shopOpen()` (novo, público) antes de qualquer outra coisa.
   Fora da loja, só mostra "Você não está na Loja Secreta..." em
   vermelho e o painel fica onde está — sem `fitScreen`, sem fechar.
8. **Execução mais rápida (autonomia do assistente):** pausas
   humanizadas encurtadas em ~30% em todos os pontos
   (`humanPause` padrão 0,05-0,18s; antes 0,08-0,28s);
   `SECONDS_PER_CLICK` 0,8 -> 0,55s; `BUTTON_WAIT` 0,12 -> 0,10s.
   Micro-pausas: só a partir do refresh 25 (antes podiam cair logo
   no início), chance 4% -> 3%, duração 5-15s -> 4-9s. A aleatoriedade
   continua (intervalos sorteados, hesitações, ordem embaralhada);
   nada da lógica de detecção/compra foi tocado.
9. **Andando de verdade + auto-hide:** ao iniciar, o painel minimiza
   sozinho (`showPanel(false)`) e a bolha toca a animação `WALKING`
   enquanto o bot trabalha (antes mostrava a imagem estática de
   dormir). Ao terminar, o painel reabre sozinho como antes.
10. **Pet mais vivo:** a bolha tem o próprio `CatAnimator` (mesmo
    humor do gato do painel, sincronizado por `setCatMood`) e flutua
    para cima e para baixo (`ObjectAnimator`, ±6dp, 1,8s, infinito),
    como os pets dentro do Epic Seven.
11. **Toque no pet:** tocar a bolha faz ele pular de alegria, mostra
    um balão de fala "Kyuu!" por ~1,2s e abre o painel (~0,7s depois).
    O gato do painel também diz "Kyuu!" quando tocado.
12. **Ortografia pt:** revisão completa das traduções pt em `Lang.kt`
    e `LangExtra.kt` — frases agora começam com maiúscula, "Android"
    com maiúscula, "não mexa no mouse" (estava "nao mexe"), "Loja
    Secreta" e "Pedras Celestes" com maiúscula. Descrição de
    acessibilidade reescrita em pt-BR em `strings.xml`.
13. **Total geral removido:** cartão de totais acumulados removido da
    tela principal (o resumo por execução continua aparecendo quando
    o bot termina). O registro interno continua, só não é exibido.
14. **Idioma automático:** na primeira abertura, o app usa o idioma
    do celular quando ele está entre os 21 suportados (pt-BR incluso)
    e não mostra o seletor. Se não estiver, mostra o seletor como
    antes. O botão de idioma no fim da tela principal continua para
    trocar manualmente.
15. **Depuração removida:** botão "copiar info de depuração" e a
    função `copyDebugInfo()` removidos.
16. **Discord e YouTube removidos:** caixas de link, nota, popup de
    Discord e as referências no `README.md` removidas.
- Versão: `versionName` 1.4 -> 1.5, `versionCode` 5 -> 6.
- Verificação: chaves/parênteses equilibrados nos arquivos editados,
  XML válidos, nenhuma referência restante a Discord/YouTube,
  depuração ou total geral no código. Não compilado aqui (sem Android
  SDK na VM) — testar no Android Studio como antes.

## Atualização 4 — 09/12/2026 (v2.4, movimentos do pet do Epic Seven)

O Ronald mandou dois vídeos do pet dentro do Epic Seven (o mesmo
gatinho azul da arte do Arkynho) e pediu para recriar os movimentos
no projeto. O que o pet faz nos vídeos: trota atrás da heroína,
dá pulinhos, balança o rabo, balança o corpo a cada passo e fica
por perto, seguindo com um pequeno atraso.
- **Novo humor RUN (`CatMood.kt` + `res/drawable/cat_run.xml`):** o
  mesmo ciclo de caminhada (5 frames), mais rápido — 90ms por frame
  em vez de 120ms. É o trote do pet quando ele passeia.
- **Motor de vida do pet (`OverlayService.kt`, `startPetLife`):**
  enquanto o painel está minimizado, a cada 2,5-6s (sorteado) o pet
  faz um truque: passeio (corre 24-56dp para o lado com o humor RUN
  ou WALKING), pulo (arco de parábola de ~20dp em 450ms, com
  estica-e-encolhe — `scaleY`/`scaleX` — e o humor EXCITED no ar),
  abano de rabo (balanço de rotação de ±6° por ~0,9s) ou piscada
  (BLINK). Depois volta a andar (se o bot está rodando) ou a ficar
  parado.
- **Limites de bom senso:** ele nunca passeia para longe de onde
  você deixou ele (no máximo ~56dp para o lado, dentro da tela);
  arrastar a bolha cancela o passeio na hora e pausa novos passeios
  por 4s; se ele estiver dormindo (timer de 90s), os truques não
  acordam ele; ao abrir o painel ou desligar, tudo é cancelado e a
  bolha volta ao normal (rotação e escala zeradas).
- A flutuação suave da v2.3 continua por baixo de tudo (é outro
  eixo de animação, não briga com o pulo nem com o passeio).
- Versão: `versionName` 1.5 -> 1.6, `versionCode` 6 -> 7.
- Verificação: chaves/parênteses equilibrados, XML válidos, todos
  os frames do `cat_run.xml` existem, sem referências órfãs. Não
  compilado aqui (sem Android SDK na VM) — testar no Android Studio.

## Atualização 5 — 09/12/2026 (v2.5, coreografia do pet de batalha)

O Ronald pediu uma animação 2D no estilo pet de batalha do Epic Seven,
em quatro momentos. Os vídeos mostram: o teleporte do jogo é um flash
com um anel dourado (a heroína surge dentro dele no "BATTLE - ENEMY
ENCOUNTER"), e a tela de detalhes do pet ("Arkinho do Jardim de
Infância") é onde ele olha para os lados, gira e fica tonto, depois
balança parado. Sobre a Yuna Engine: ela é proprietária da Super
Creative / Smilegate, não há código público da animação do pet — a
recriação foi feita com o sistema de animação do Android sobre os
frames que já tínhamos.
1. **Caminhada no lugar ao iniciar (botão "Kyuu!"):** ao iniciar, a
   bolha continua com o humor WALKING e ganha um balanço lateral
   contínuo (`translationX` ±8dp, 1,2s) por baixo do ciclo de
   caminhada, com o balanço vertical da flutuação — a sensação de
   andar sem sair do lugar. O gato do painel ganha o mesmo balanço
   (±6dp) quando o painel é reaberto com o bot rodando. O visual
   continua fiel aos frames originais. Limite honesto: orelhas, cauda
   e penugem não se mexem separadas porque já vêm desenhadas dentro
   de cada frame — para mexerem sozinhas seria preciso a arte em
   camadas separadas.
2. **Teleporte ao abrir as opções:** abrir "Opções" no painel faz o
   gato do painel teleportar para fora em ~300ms — flash dourado
   radial no lugar dele, encolhe, gira 180° e some (fica INVISIBLE),
   para não atrapalhar o combate. Implementado em `toggleOptions()`.
3. **Teleporte de volta ao fechar as opções:** ele reaparece com
   flash dourado e faz a entrada da tela de detalhes do pet —
   teleporte de entrada (cresce girando), olha para um lado e para o
   outro (rotação -12°/+12°), gira 720° e fica tonto (balanço de
   rotação diminuindo), depois entra no balanço parado em loop
   (rotação ±5° + deslocamento ±4dp, 2,6s) até outra coisa assumir.
   Se o bot estiver rodando, a entrada é só o teleporte + caminhada,
   sem a parte tonta. A sequência usa `AnimatorSet` com um token de
   geração: abrir as opções, iniciar o bot ou desligar cancela a
   entrada no meio sem deixar o gato torto.
4. **Teleporte no fim da caminhada:** ao terminar a execução, a bolha
   teleporta para fora com o flash dourado e só então o painel reabre
   e o gato do painel entra com a sequência tonta (comemoração
   EXCITED / alerta ALERT continua junto, pois usa os frames e não
   a transformação da tela).
- Segurança: ao reabrir o painel, o gato é sempre devolvido ao estado
  normal (visível, opaco, escala e rotação zeradas); se o usuário
  desligar no meio do teleporte, o retorno é cancelado (`running`).
- Versão: `versionName` 1.6 -> 1.7, `versionCode` 7 -> 8.
- Verificação: chaves/parênteses equilibrados, sem referências órfãs.
  Não compilado aqui (sem Android SDK na VM) — testar no Android
  Studio.

## Atualização 6 — 09/12/2026 (v2.6, bolha sem quadrado)

O Ronald achou feio o quadrado ao redor do Arky quando o boot está
flutuante — parecia preso, sem liberdade. A causa era o fundo da
bolha: um retângulo escuro (`pill(BG, 3)`) com borda azul de 2dp
(`ACCENT`). Os frames do gato já são transparentes e a janela já é
translúcida, então o quadrado era só esse fundo.
- **Bolha sem fundo (`OverlayService.kt`, `buildUi`):** a bolha não
  tem mais fundo nenhum (`background = null`) e perdeu o padding de
  4dp — o pet flutua solto sobre o jogo, só ele, com a animação
  (CatAnimator) como fundo. O toque continua na mesma área de 56dp,
  e o balão de fala "Kyuu!" continua com seu fundo (é texto e
  precisa dele para ler). O painel e o gato do painel não mudam.
- Versão: `versionName` 1.7 -> 1.8, `versionCode` 8 -> 9.
- Verificação: chaves/parênteses equilibrados, sem `pill(BG)` na
  bolha. Não compilado aqui (sem Android SDK na VM) — testar no
  Android Studio.

## Atualização 7 — 09/12/2026 (v2.7, ícones nos seletores de itens)

O Ronald mandou os três ícones do jogo e pediu para melhorar o
template dos seletores: moeda mística (vermelha), marca-página
(compasso azul) e amizade (coração verde), como forma visual para
facilitar o manuseio do aplicativo.
- **Novos recursos:** `item_bookmark.png`, `item_mystic_medal.png` e
  `item_friendship.png` em `res/drawable-nodpi/` (as imagens que o
  Ronald mandou, sem edição).
- **`Item.iconRes` (`Config.kt`):** cada item agora carrega o recurso
  do seu ícone (bookmark, medal, friendship).
- **Linhas com ícone (`OverlayService.kt`, `itemCheck`):** cada
  seletor nas Opções agora é uma linha com o ícone do item (24dp,
  cantos arredondados para combinar com o painel) ao lado da caixa
  de seleção com o nome. Tocar no ícone também marca/desmarca a
  caixa, para ficar fácil de usar. Os outros seletores (opções de
  comportamento) continuam só com texto.
- Versão: `versionName` 1.8 -> 1.9, `versionCode` 9 -> 10.
- Verificação: chaves/parênteses equilibrados, os três ícones
  existem e todos os `Item(...)` passam `iconRes`. Não compilado
  aqui (sem Android SDK na VM) — testar no Android Studio.

## Atualização 8 — 09/12/2026 (v2.8, seletores idênticos ao print)

O Ronald mandou prints do app e perguntou se o template estava
arrumado — se não, queria idêntico aos prints. Comparando com a
v2.7, o que faltava era a posição dos ícones: nos prints o ícone
fica DEPOIS do nome do item (caixa + nome + ícone), e a v2.7
colocava ANTES da caixa.
- **Seletores (`OverlayService.kt`, `itemCheck`):** a linha agora é
  caixa de seleção + nome + ícone do item (24dp, cantos
  arredondados), igual ao print. Tocar no ícone continua
  marcando/desmarcando a caixa.
- O que NÃO mudou de propósito: os prints são da versão antiga
  (v2.2) — mostram "total geral", "2. acessibilidade", "Kyuu!
  Chamar o Arky", fundo estrelado e os botões "Kyuu! Iniciar" /
  "olhar". Tudo isso foi alterado na v2.3 a pedido do Ronald
  (total removido, "Patinhas do Arky (Acessibilidade)", "Kyuu!
  Começar!", "Visão do Arky", fundo do cavaleiro). Não reverti
  nada disso; se ele quiser algum item de volta, é só dizer.
- Versão: `versionName` 1.9 -> 1.10, `versionCode` 10 -> 11.
- Verificação: chaves/parênteses equilibrados. Não compilado aqui
  (sem Android SDK na VM) — testar no Android Studio.

## Atualização 9 — 09/12/2026 (v2.9, contagem com ícones)

O Ronald sugeriu trocar os nomes da contagem pelos ícones durante
a execução: em vez de "Marca-páginas: 5", mostrar o ícone e o
número.
- **Contagem ao vivo (`OverlayService.kt`, `refreshStats` +
  `itemCountSpan`):** a linha de estatísticas do painel agora
  mostra "Renovações N" na primeira linha e, na segunda, os três
  itens com ícone + quantidade (ex.: [marca-página] 5
  [medalha] 50 [amizade] 0), usando `ImageSpan` de 16dp. A amizade
  entrou na contagem (antes só apareciam marca-páginas e medalhas)
  e também dispara a comemoração do gato quando uma compra cai.
  Se o ícone não carregar por algum motivo, o nome em texto é
  usado como reserva.
- O resumo final (status e notificação) continua em texto, porque
  a notificação não aceita imagens.
- Versão: `versionName` 1.10 -> 1.11, `versionCode` 11 -> 12.
- Verificação: chaves/parênteses equilibrados. Não compilado aqui
  (sem Android SDK na VM) — testar no Android Studio.

## Atualização 10 — 09/12/2026 (v2.10, Modo Seguro)

A pedido do Ronald, para testar com mais tranquilidade na conta
principal: um Modo Seguro que deixa o bot bem mais cauteloso.
- **Interruptor (`Settings.kt` + Opções):** "Modo seguro" nas
  Opções, com nota explicativa. Desligado por padrão — nada muda
  para quem não ligar.
- **Ritmo mais devagar (`Bot.kt`, `humanPause`):** com o modo
  ligado, todas as pausas humanas ficam ~20% mais longas.
- **Pausas mais longas (`Bot.kt`):** descansos após 1.000 pedras
  passam de 30-150s para 45-300s (até 5 min); micro-pausas ficam
  mais frequentes (5% em vez de 3%) e mais longas (5-15s em vez
  de 4-9s).
- **Limite com margem (`Bot.kt`, `run`):** o limite de pedras é
  sorteado +/-5% uma vez por execução (ex.: 300 vira 285-315),
  para nunca parar sempre no número exato.
- **Atraso de reação (`Bot.kt`, `buy`):** antes de cada compra, o
  bot espera 0,4-1,2s, como um humano que precisa perceber o item.
- **Primeiro refresh (`Bot.kt`, `run`):** antes do primeiro
  refresh, o bot olha a loja por 3-10s sorteados.
- **Sessão de 90 minutos (`Bot.kt`, `limitReached`):** com o modo
  ligado, a execução para sozinha aos 90 minutos (`end =
  "safe_time"`) e avisa ("O modo seguro parou a execução após 90
  minutos. Descanse 20 minutos."). O descanso de 20 minutos é
  guardado (`settings.safeCooldownUntil`) e o botão de iniciar
  recusa começar antes dele acabar, mostrando quantos minutos
  faltam (`safe_cooldown`).
- Strings novas `opt_safe`, `opt_safe_note`, `safe_stopped` e
  `safe_cooldown` em inglês e português (outras línguas usam o
  inglês).
- Versão: `versionName` 1.11 -> 1.12, `versionCode` 12 -> 13.
- Verificação: chaves/parênteses equilibrados, as duas chamadas
  de `Bot(...)` continuam válidas (o `look` usa o padrão
  desligado). Não compilado aqui (sem Android SDK na VM) —
  testar no Android Studio.

## Atualização 11 — 09/12/2026 (v2.11, Modo Seguro mais leve)

O Ronald achou as pausas do Modo Seguro longas demais. Os valores
foram suavizados — a proteção continua, mas o bot não fica parado
tanto tempo.
- **Ritmo (`Bot.kt`, `humanPause`):** pausas ~10% mais longas em
  vez de ~20%.
- **Descansos (`Bot.kt`):** teto de 300s para 180s (até 3 min);
  faixas 40-80s, 80-120s, 120-160s, depois 140-180s.
- **Micro-pausas (`Bot.kt`):** chance 5% para 4%, duração 5-15s
  para 4-10s.
- **Atraso de reação (`Bot.kt`, `buy`):** 0,4-1,2s para 0,3-0,8s.
- **Primeiro refresh (`Bot.kt`, `run`):** olhada inicial de 3-10s
  para 2-5s.
- **Descanso (`OverlayService.kt`):** de 20 para 10 minutos após
  a parada de 90 minutos (textos `opt_safe_note` e
  `safe_stopped` atualizados em inglês e português).
- Mantidos: sessão de 90 minutos, limite de pedras com margem
  de +/-5%, e o bloqueio de início durante o descanso.
- Versão: `versionName` 1.12 -> 1.13, `versionCode` 13 -> 14.
- Verificação: chaves/parênteses equilibrados. Não compilado
  aqui (sem Android SDK na VM) — testar no Android Studio.

## Atualização 12 — 09/12/2026 (v2.12, popup de renovação + pet 2D em camadas)

O Ronald testou e o bot parou no primeiro refresh com "O popup de
Renovando não apareceu", mesmo com o popup aberto na tela. Ele também
pediu o pet animado em 2D, com as partes se mexendo separadas.
- **Causa do bug (confirmada por teste):** o template do diálogo
  `dialogo_confirmar.png` estava desatualizado — o jogo mudou o popup
  e os botões ficaram bem maiores. O melhor casamento do template
  antigo na tela atual deu 0,841, abaixo do limite 0,9, então o bot
  desistia com o popup na frente dele.
- **Correção (`assets/modelos/dialogo_confirmar.png`):** template novo,
  recortado do próprio vídeo do Ronald (botão Confirmar, 230x70).
  Testado: casamento 1,000 no botão certo e 0,322 sem o diálogo
  (sem falso positivo).
- **`Config.kt`:** `DIALOG_REGION` ampliada para (600,560,1180,700)
  para cobrir os dois botões; `DX_CONFIRM` agora é 0, porque o
  clique é o centro do template (o centro do Confirmar).
- **`Bot.kt`, `openDialog`:** espera o dobro (30 -> 60 tentativas)
  para o diálogo terminar de aparecer.
- **`Bot.kt`, `refresh`:** se o popup não for achado, o bot confere
  se a lista já mudou; se mudou, a renovação aconteceu (por exemplo,
  confirmada pelo usuário) e ele segue em frente em vez de parar.
  Só falha mesmo se a lista não mudou.
- **Versão visível (`MainActivity.kt`):** a tela inicial agora mostra
  "Arkynho Boot v1.14" no rodapé, para nunca haver dúvida de qual
  build está instalada. `build.gradle.kts` ganhou `buildFeatures
  { buildConfig = true }` para o `BuildConfig.VERSION_NAME` existir.
- **Pet 2D em camadas (`CatMood.kt`, `OverlayService.kt`):** o rabo
  foi separado do corpo (`pet_tail.png`, extraído dos frames de
  andar) e o corpo ganhou versões sem rabo (`pet_body_walk_01..05`,
  novas animações `cat_walk_nt.xml` / `cat_run_nt.xml`). A bolha
  agora é um `FrameLayout` com corpo + rabo; enquanto o pet anda ou
  corre, o corpo usa a animação sem rabo e o rabo abana sozinho,
  girando ao redor da base (±12° andando, ±16° correndo). Nos outros
  humores (parado, dormindo, feliz, alerta, animado, piscar) ele usa
  os frames completos de antes e o rabo some — o gato do painel não
  muda. O teleporte, o pulo e o balanço da bolha continuam iguais,
  porque animam a bolha inteira.
- **Limite honesto:** o abanar do rabo vale para andar/correr. O
  rabo parado ainda é o do frame completo; separar as camadas do
  parado/dormindo é o próximo passo, e o Ronald pode mandar as
  imagens separadas se tiver.
- Versão: `versionName` 1.13 -> 1.14, `versionCode` 14 -> 15.
- Verificação: chaves/parênteses equilibrados; XMLs novos lidos;
  template novo testado por casamento de imagem. Não compilado aqui
  (sem Android SDK na VM) — testar no Android Studio.

## Atualização 13 — 09/12/2026 (v2.13, ícones sem fundo)

O Ronald mandou as imagens novas dos itens e do gatinho e não gostou
do fundo: os ícones antigos tinham fundo escuro e os novos vieram com
fundo branco, e o ícone do lançador tinha a moldura dourada.
- **Ícones sem fundo:** o fundo branco dos 4 ícones novos (coração
  da amizade, medalha mística, marca-páginas e pedra celeste) e o
  fundo escuro do gatinho foram removidos (flood-fill a partir das
  bordas, com tolerância fixa para não vazar para dentro do desenho).
  Todos agora são PNG com transparência.
- **Seletores (`OverlayService.kt`, `itemCheck`):** os três ícones
  foram trocados pelas versões novas e sem fundo, e o quadrado
  escuro arredondado que ficava atrás deles foi removido — agora o
  ícone flutua limpo, sem quadrado.
- **Pedras celestes:** o cristal azul que o Ronald mandou virou o
  ícone da linha "Pedras Celestes" nas opções
  (`item_skystone.png`).
- **Ícone do lançador (`mipmap-xxhdpi/ic_launcher.png`):** trocado
  pelo gatinho novo (o da cauda grande), sem fundo, centralizado na
  área segura do ícone.
- **Template antigo:** o Ronald perguntou por que o template não
  ficou fiel ao que ele pediu (prints antigos). Investigação: as
  diferenças são as mudanças da v2.3, que ele mesmo pediu na lista
  de 16 itens — fundo da tela, "total geral" removido, rótulos
  ("Patinhas do Arky", "Kyuu", "Visão do Arky") e botões. Nada foi
  revertido nesta versão; ele vai escolher o que quer de volta.
- Versão: `versionName` 1.14 -> 1.15, `versionCode` 15 -> 16.
- Verificação: chaves/parênteses equilibrados; ícones conferidos
  (RGBA com transparência). Não compilado aqui (sem Android SDK na
  VM) — testar no Android Studio.

## Atualização 14 — 09/12/2026 (v2.14, template antigo restaurado)

O Ronald pediu para deixar o app igual aos prints do template que ele
mandou. As diferenças eram as mudanças cosméticas da v2.3, então o
visual antigo voltou — só o visual, nada da funcionalidade mudou.
- **Fundo estrelado (`bg_stars.jpg`, novo):** céu noturno gerado
  (gradiente azul escuro, estrelas, constelações e nuvens suaves),
  usado na tela inicial no lugar do cavaleiro (`bg_main.jpg`
  removido; o arquivo do cavaleiro continua no zip da v2.13 se ele
  quiser de volta).
- **Textos em pt-BR (`Lang.kt`, `LangExtra.kt`):** voltaram os
  rótulos dos prints, em minúsculo e com os emojis — "1. Arky
  flutuando sobre o jogo ✨", "2. acessibilidade ⚙️", "3. chamar o
  Arky 🐾", "Kyuu! Chamar o Arky", "renovador da loja secreta do
  epic seven", "ainda não permitido", "desligado, ative o Arkynho
  Boot na lista", "total geral" / "zerar", e no painel "opções",
  "ocultar", "sair", "Kyuu! Iniciar 🐾", "espiar / olhar",
  "abra a loja secreta no jogo e aperte iniciar.", "pedras
  celestes", "parar antes (opcional)", "ajuste automático da tela".
  Nomes dos itens também em minúsculo ("marca-páginas da aliança"
  etc.).
- **"total geral" (`MainActivity.kt`):** o cartão de totais de volta,
  com renovações/marca-páginas/medalhas/ouro gasto e o botão "zerar"
  (os totais continuavam sendo gravados, só a tela tinha sumido).
- **Bordas douradas:** botões da tela inicial (`MainActivity`,
  `button()`) e do painel (`OverlayService`, `bigBtn()`), cartões e
  a borda do painel ganharam contorno dourado, como nos prints.
- **Abas do painel:** ícones antes do texto (⚙️ opções, 👁️ ocultar,
  🚪 sair).
- **Acessibilidade (`AndroidManifest.xml`):** o rótulo do serviço
  voltou a ser "Arkynho Boot" (era "Patinhas do Arky
  (Acessibilidade)" desde a v2.3).
- **Título dourado:** "Arkynho Boot" na tela inicial e no painel
  agora é dourado, como nos prints.
- Mantidos: modo seguro, pet em camadas com rabo, correção do
  popup de renovação, ícones sem fundo, versão na tela inicial,
  detecção de idioma.
- Versão: `versionName` 1.15 -> 1.16, `versionCode` 16 -> 17.
- Verificação: chaves/parênteses equilibrados; `bg_stars.jpg`
  conferido; sem referências ao `bg_main`. Não compilado aqui (sem
  Android SDK na VM) — testar no Android Studio.

## Atualização 15 — 09/12/2026 (v2.15, arte do template)

O Ronald mandou as imagens do template de verdade (botões, moldura do
painel, banner com o título, gatinho limpo e o céu estrelado), e elas
entraram no app no lugar dos desenhos aproximados da v2.14.
- **Céu estrelado (`bg_stars.jpg`):** agora é a foto do céu que ele
  mandou (Via Láctea, constelações e nuvens), no lugar do céu gerado
  na v2.14.
- **Botões (`btn_primary.9.png`, `btn_dark.9.png`):** os botões
  azul-brilhante e azul-escuro com borda dourada e as pontas
  ornamentadas, como imagens 9-patch — esticam no meio e as pontas
  não deformam. Botões da tela inicial e do diálogo de idioma usam
  eles. Os botões do painel (lado a lado, estreitos) continuam com
  a borda dourada simples da v2.14, porque o desenho ornamental não
  caberia no texto ali.
- **Moldura do painel (`panel_frame.9.png`):** a moldura ornamentada
  (céu estrelado no topo, divisor dourado, cantos com arabescos)
  virou o fundo do painel flutuante, como 9-patch — o corpo estica
  e o topo/rodapé ficam fixos.
- **Banner (`banner_title.png`):** o cabeçalho da tela inicial
  agora é o banner "Arkynho Boot" com o gatinho, no lugar do gato
  animado + título em texto. O gato animado continua no painel
  flutuante, onde ele é o pet.
- **Ícone (`ic_launcher.png`):** trocado pelo gatinho limpo de
  frente, com bolhas e estrelinhas, sem fundo.
- **Caixas de texto (`bg_arky_input.xml`):** as caixas de pedras
  celestes e das metas ganharam a borda dourada do template (antes
  era azul). Essa veio da estrutura de código que outra IA gerou e
  o Ronald mandou analisar — o resto daquela estrutura (layouts
  XML) não foi usado porque o projeto monta a tela por código e não
  tem as dependências (ConstraintLayout/AppCompat) nem pasta
  res/layout; reescrever tudo em XML seria um retrabalho grande e
  arriscado para o que já funciona.
- Versão: `versionName` 1.16 -> 1.17, `versionCode` 17 -> 18.
- Verificação: chaves/parênteses equilibrados; 9-patches conferidos
  (marcas de esticamento e de conteúdo, cantos transparentes);
  `bg_arky_input.xml` válido; referências de drawable conferidas.
  Não compilado aqui (sem Android SDK na VM) — testar no Android
  Studio.

## Atualização 16 — 09/12/2026 (v2.16, volta ao template)

O Ronald testou a v2.15 e reprovou: os botões ficaram enormes e
engessados, parecendo PNG colado, e o ícone tinha sido trocado sem
autorização. Ele mandou os prints do template de novo como referência.
- **Botões de volta ao compacto:** os botões 9-patch ornamentados
  (`btn_primary`/`btn_dark`) saíram — a imagem é um banner largo e
  alto demais para virar botão, então o 9-patch forçava uma altura
  mínima de ~80dp e as pontas ficavam gigantes. Voltou o botão
  programático da v2.14: pílula azul (ACCENT) ou escura (EDGE) com
  borda dourada fina, altura normal, igual ao template.
- **Painel de volta ao limpo:** a moldura ornamentada 9-patch
  (`panel_frame`) saiu — voltou a pílula escura com borda dourada
  da v2.14, igual ao painel dos prints.
- **Cabeçalho de volta:** o banner "Arkynho Boot" saiu — voltou o
  gato animado (idle) + título dourado + subtítulo, igual ao
  template.
- **Ícone de volta:** o ícone voltou a ser o gato de rabo grande
  da v2.13 (byte a byte igual ao do zip da v2.13). O gatinho limpo
  de frente da v2.15 saiu — foi trocado sem autorização, desculpa.
  Os arquivos ornamentados (`btn_primary.9.png`, `btn_dark.9.png`,
  `panel_frame.9.png`, `banner_title.png`) foram removidos do
  projeto; continuam no zip da v2.15 se ele quiser de volta.
- **Mantido da v2.15:** o céu estrelado (foto que ele mandou) como
  fundo da tela inicial e as caixas de texto com borda dourada
  (`bg_arky_input.xml`) — os dois combinam com o template e não
  tinham o problema dos botões.
- Versão: `versionName` 1.17 -> 1.18, `versionCode` 18 -> 19.
- Verificação: chaves/parênteses equilibrados; nenhuma referência
  aos drawables removidos; ícone conferido byte a byte com a v2.13.
  Não compilado aqui (sem Android SDK na VM) — testar no Android
  Studio.

## Atualização 17 — 09/12/2026 (v2.17, logo do rabo grande)

O Ronald escolheu o gato de rabo grande para o logo.
- **Cabeçalho (`MainActivity.kt`, `cat_logo.png` novo):** a tela
  inicial agora mostra o gato de rabo grande (fundo escuro
  removido, 335x478) no lugar do gato idle animado. O ícone do app
  continua o mesmo gato de rabo grande. O gato animado continua no
  painel flutuante, onde ele é o pet.
- **"total geral":** fica — está na imagem base do template. (O
  Ronald tinha pedido para tirar os totais na v2.3, mas na
  restauração do template ele voltou; se ele quiser tirar, é só
  falar.)
- Versão: `versionName` 1.18 -> 1.19, `versionCode` 19 -> 20.
- Verificação: chaves/parênteses equilibrados; `cat_logo.png`
  conferido (fundo removido, gato intacto). Não compilado aqui
  (sem Android SDK na VM) — testar no Android Studio.

## Atualização 18 — 09/12/2026 (v2.18, sem "total geral")

O Ronald mandou o print do template de novo e confirmou: igual a
ele, mas sem o "total geral".
- **"total geral" removido (`MainActivity.kt`):** o cartão de
  totais saiu da tela inicial. Os totais continuam sendo gravados
  internamente (`Settings.kt`), só a tela sumiu — igual à v2.3.
- O resto fica exatamente como no print: gato de rabo grande no
  cabeçalho, título dourado, 3 cartões, botões compactos em pílula
  azul com borda dourada, fundo estrelado.
- Versão: `versionName` 1.19 -> 1.20, `versionCode` 20 -> 21.
- Verificação: chaves/parênteses equilibrados; nenhuma referência
  ao cartão removido na tela. Não compilado aqui (sem Android SDK
  na VM) — testar no Android Studio.

## Atualização 19 — 09/12/2026 (v2.19, painel mais largo)

O Ronald mandou um print do painel flutuante: ele estava estreito
demais e os botões "Kyuu! Iniciar" e "espiar / olhar" quebravam o
texto em duas linhas, ficando altos e estranhos — muito longe do
template, onde os dois cabem numa linha só.
- **Largura mínima (`OverlayService.kt`, painel):** o painel agora
  tem `minimumWidth` de 300dp. A janela é WRAP_CONTENT, então ele
  pode crescer se o conteúdo pedir, mas nunca fica mais estreito
  que isso.
- **Botões de uma linha (`bigBtn`):** texto 13sp -> 12sp, `maxLines
  = 1` com reticências, padding lateral 8dp -> 6dp. Com o painel
  de 300dp cada botão tem ~125dp para o texto, e "Kyuu! Iniciar 🐾"
  cabe numa linha só.
- Versão: `versionName` 1.20 -> 1.21, `versionCode` 21 -> 22.
- Verificação: chaves/parênteses equilibrados; `TextUtils`
  importado. Não compilado aqui (sem Android SDK na VM) — testar
  no Android Studio.

## Atualização 20 — 09/12/2026 (v2.20, banner responsivo + ícone limpo)

O Ronald mandou o banner, o gatinho limpo e o print do painel como
o visual que ele quer, e pediu para as imagens ficarem responsivas
(ou passar as medidas para ele ajustar).
- **Cabeçalho (`MainActivity.kt`, `banner_title.png` de volta):** a
  tela inicial agora usa o banner "Arkynho Boot" com o gato de rabo
  grande, responsivo — largura total da tela, altura seguindo a
  proporção da imagem (1740x535, ~110dp de altura num celular de
  360dp). O fundo branco foi removido. O `cat_logo.png` + título em
  texto saíram; o banner já traz os dois.
- **Ícone (`ic_launcher.png`):** trocado pelo gatinho limpo de
  frente, com bolhas e estrelas, sem fundo (o que o Ronald mandou
  agora). Se ele preferir o de rabo grande de volta no ícone, é só
  falar.
- **Painel e botões:** ficam como no print que ele mandou — painel
  com largura mínima de 300dp e botões de uma linha só (v2.19), em
  pílula azul/escura com borda dourada, igual ao template.
- Medidas para referência: banner 1740x535 (proporção 3,25:1);
  painel mínimo 300dp de largura; botões do painel ~44dp de altura,
  texto 12sp; ícone 192x192.
- Versão: `versionName` 1.21 -> 1.22, `versionCode` 22 -> 23.
- Verificação: chaves/parênteses equilibrados; banner e ícone
  conferidos (fundos removidos). Não compilado aqui (sem Android
  SDK na VM) — testar no Android Studio.

## Atualização 21 — 09/12/2026 (v2.21, fonte serifada + painel fixo)

O Ronald mandou um print do painel sobre o jogo: os botões ainda
quebravam e o visual estava horrível, com cara de ferramenta de
debug — nem parecia modificado.
- **Fonte (`OverlayService.kt`, `MainActivity.kt`):** tudo que era
  `Typeface.MONOSPACE` virou `Typeface.SERIF`. A fonte mono era o
  que mais deixava o app com cara de ferramenta; a serifada é a do
  template. De quebra, a serifada é mais estreita, então os botões
  cabem melhor numa linha só.
- **Largura do painel (`OverlayService.kt`):** agora é fixa —
  `rootParams.width = dp(320)` — em vez de depender só do
  `minimumWidth`. Assim o painel sempre tem 320dp e os dois botões
  de baixo cabem numa linha cada.
- **Gato do cabeçalho:** 32dp -> 40dp, mais visível, como no
  template.
- Versão: `versionName` 1.22 -> 1.23, `versionCode` 23 -> 24.
- Verificação: chaves/parênteses equilibrados; nenhum MONOSPACE
  restante. Não compilado aqui (sem Android SDK na VM) — testar no
  Android Studio.

## Atualização 22 — 09/12/2026 (v2.22, logo do painel + painel fiel)

O Ronald mandou o print do painel com as opções abertas e pediu
para deixar fielmente assim. E deixou claro: o gatinho da animação
só aparece depois de clicar em iniciar ou ocultar (a bolha) — ele
não precisa aparecer no logo.
- **Logo do painel (`OverlayService.kt`, `cat_logo.png` de volta):**
  o cabeçalho agora mostra o gato de rabo grande (imagem estática,
  72dp) + "Arkynho Boot". O gato animado saiu do cabeçalho — ele
  vive só na bolha flutuante, como o Ronald pediu.
- **Fim da coreografia do cabeçalho:** removidos `catAnimator`,
  `headerEntrance`, `startHeaderSway`/`stopHeaderSway`,
  `startHeaderWalk`/`stopHeaderWalk`, `cancelEntrance` e os campos
  de animação. A bolha mantém a vida de pet (v2.4: corridas, pulos,
  abano de rabo, piscadas) e o teleporte de fim de execução.
  `setCatMood` agora só mexe na bolha.
- **A causa real do painel estreito:** a largura era recalculada
  depois (`coerceIn(dp(200), dp(250))`) e anulava o fix da v2.21.
  Agora o limite é 300-320dp — os botões cabem numa linha só.
- **Abas como no template:** sem fundo de pílula, só texto com
  ícone e divisórias douradas entre elas.
- **Checkboxes dourados:** a cor do check passou de azul (ACCENT)
  para dourado (GOLD), como no print.
- **Botão "olhar":** com as opções abertas ele encurta para
  "olhar" (novo `look_short` em pt/en; outras línguas usam o "look"
  em inglês). Fechado, volta a "espiar / olhar".
- Versão: `versionName` 1.23 -> 1.24, `versionCode` 24 -> 25.
- Verificação: chaves/parênteses equilibrados; nenhuma referência
  ao `catAnimator` ou à coreografia do cabeçalho. Não compilado aqui
  (sem Android SDK na VM) — testar no Android Studio.

## Atualização 23 — 09/12/2026 (v2.23, ícones refeitos)

O Ronald achou os ícones dos itens desproporcionais e com falhas:
o marca-páginas tinha uma mancha branca, o coração era minúsculo,
e o fundo nem parecia transparente.
- **Ícones refeitos do zero (`item_bookmark.png`,
  `item_mystic_medal.png`, `item_friendship.png`,
  `item_skystone.png`):** o fundo branco agora é removido por
  limiar de cor (qualquer pixel quase branco vira transparente),
  não só por inundação a partir das bordas. A mancha branca era
  fundo branco preso DENTRO do laço da fita e dos vãos do anel do
  marca-páginas — a inundação não alcançava lá dentro. Agora esses
  vãos são transparentes.
- **Tamanho proporcional:** cada ícone foi recortado justo na arte
  e redimensionado para o mesmo lado maior (112px) num canvas de
  128px. Antes o coração ocupava só 13% do canvas e o
  marca-páginas 53%; agora os quatro ficam entre 35% e 41% — mesmo
  peso visual na tela.
- Conferido numa prévia sobre fundo escuro (cor do painel): os
  quatro limpos, sem mancha, e do mesmo tamanho. Resta um leve
  halo claro nas bordas do coração e do cristal, vindo do borrão
  do JPEG original — quase imperceptível no tamanho de exibição
  (24dp).
- Versão: `versionName` 1.24 -> 1.25, `versionCode` 25 -> 26.
- Verificação: PNGs 128x128 RGBA com alfa; referências em
  `Config.kt` e `OverlayService.kt` inalteradas. Não compilado aqui
  (sem Android SDK na VM) — testar no Android Studio.

## Atualização 24 — 09/12/2026 (v2.24, erro de compilação + visual do protótipo)

O Ronald abriu o protótipo web, achou a estrutura aproveitável e
pediu para puxar os dados para o projeto. E ao compilar no Android
Studio deu erro no `OverlayService` em `startWalkSway`, linha 619.
- **Erro de compilação (a causa):** na limpeza do gato do cabeçalho
  (v2.22) eu removi um bloco de linhas que continha, sem querer, a
  definição de `startWalkSway` — a função sumiu, mas
  `startBubbleWalk` continuava chamando ela. A função foi
  recolocada, idêntica à original, logo antes de `startBubbleWalk`.
- **Visual do protótipo (`styles.css` aplicado):** o painel e os
  botões agora usam os gradientes do protótipo web em vez de cor
  chapada — fundo do painel em gradiente azul-marinho
  (#284C6F → #0D2743 → #0B2037), botão principal em gradiente azul
  (#5E91BC → #28567F → #1D456C), botão secundário em gradiente
  azul-escuro (#456783 → #294A68) e o estado "parar" em gradiente
  vermelho. Bordas douradas mantidas. A tela inicial usa os mesmos
  gradientes nos botões. O HTML/JS em si não entrou no app (o app é
  Kotlin; o protótipo serviu como especificação de design).
- Versão: `versionName` 1.25 -> 1.26, `versionCode` 26 -> 27.
- Verificação: chaves/parênteses equilibrados; `startWalkSway`
  definido e chamado; `grad()` e os gradientes presentes nos dois
  arquivos. Não compilado aqui (sem Android SDK na VM) — testar no
  Android Studio.

## Atualização 25 — 09/12/2026 (v2.25, botões com as imagens)

O Ronald mandou as duas imagens de botão e pediu: a primeira
(azul escuro com borda dourada) como os botões, e a segunda (azul
claro brilhante) como o estado de clique, quando o usuário aperta e
o botão fica destacado.
- **Botões com as imagens (`btn_primary.9.png`,
  `btn_primary_pressed.9.png`, `btn_selector.xml`):** as duas
  imagens viraram 9-patch (fundo branco removido, recortadas e
  normalizadas para o mesmo tamanho, 760x100) e estão num seletor —
  a escura é o estado normal e a clara é o estado pressionado. O
  seletor é o fundo dos botões do painel (`bigBtn`) e da tela
  inicial (`button()`).
- **Diferente da v2.15:** lá as imagens entraram em tamanho cheio
  (2048px) e os botões ficaram enormes e duros. Agora elas foram
  reduzidas antes de virar 9-patch e estão em `drawable-xxhdpi`, com
  as regiões de esticamento no meio (longe das pontas douradas) —
  então o botão fica compacto (~44dp) e a borda com as pontas se
  mantém. O estado "parar" continua com o gradiente vermelho.
- Versão: `versionName` 1.26 -> 1.27, `versionCode` 27 -> 28.
- Verificação: chaves/parênteses equilibrados; `btn_selector.xml`
  válido; as duas 9-patch presentes em `drawable-xxhdpi`. Não
  compilado aqui (sem Android SDK na VM) — testar no Android
  Studio e conferir o tamanho dos botões no celular.

## Atualização 26 — 09/12/2026 (v2.26, 6 correções do teste no aparelho)

O Ronald testou a v1.27 no aparelho, mandou o print e pediu 6
correções. Todas foram aplicadas.
1. **Cabeçalho sem o banner:** a imagem do banner
   (`banner_title.png`) saiu da tela inicial. No lugar, o gato de
   rabo grande (`cat_logo.png`, 120dp de altura, centralizado no
   topo quase encostando na margem) e abaixo a imagem com o nome
   (`title_text.png`, "Arkynho Boot" em letra dourada, largura
   total, altura pela proporção). O subtítulo continua em texto.
2. **Botões em gradiente, sem as imagens:** as imagens de botão da
   v2.25 (`btn_primary.9.png`, `btn_primary_pressed.9.png`,
   `btn_selector.xml`) foram removidas. O botão agora é gradiente:
   azul escuro normal (#1B426D → #17395F → #153151, cores tiradas
   da imagem do botão dele) e azul claro brilhante ao clicar
   (#215EA8 → #1D58A1 → #2166AA), com a moldura dourada
   (`frame_btn.9.png`) como borda externa. Vale para os botões do
   painel e da tela inicial. O "parar" continua com o gradiente
   vermelho.
3. **Proporções e o vão branco:** o vão branco abaixo dos botões
   era o halo branco das imagens de botão — sumiu com a retirada
   delas. As imagens do cabeçalho são responsivas (o gato com
   altura fixa e o nome com largura total e altura pela proporção).
4. **Textos revisados:** conferi todos os textos visíveis contra
   o template. Correções de ortografia: "português (brasil)" →
   "português (Brasil)" e "Digite quantas Pedras Celestes" →
   "Digite quantas pedras celestes" (minúsculo, como no template).
   Os demais textos já estavam iguais ao template.
5. **Ícone:** o ícone do app voltou a ser o gato de rabo grande
   (`ic_launcher.png`, fundo escuro removido, 192x192). Regra:
   NÃO trocar o ícone de novo sem autorização expressa do Ronald.
6. **Bordas externas:** os cartões da tela inicial usam a moldura
   ornada quadrada (`frame_card.9.png`) como borda externa — o
   9-patch estica ela para retangular, com os cantos (espada,
   gatinho alado) intactos. O painel flutuante mantém o gradiente
   azul-marinho com borda dourada, que ele elogiou.
- Versão: `versionName` 1.27 -> 1.28, `versionCode` 28 -> 29.
- Verificação: chaves/parênteses equilibrados; os 4 drawables XML
  válidos; sem referências a `banner_title`, `btn_selector` ou
  `btn_primary`; gato/ícone conferidos visualmente em fundo escuro
  (fundo removido, sem retângulo cinza). Não compilado aqui (sem
  Android SDK na VM) — testar no Android Studio.

## Atualização 27 — 09/12/2026 (v2.27, ortografia e alerta centralizado)

O Ronald viu a prévia da tela inicial e pediu para ajustar os
textos e centralizar o alerta vermelho. A ortografia da v2.3, que
tinha sido perdida na restauração do template (v2.14), foi trazida
de volta.
- Textos da tela inicial (frases com maiúscula no começo,
  "Android" com maiúscula, "informações" por extenso, "Loja
  Secreta" e "Iniciar" com maiúscula):
  - "Permite que o painel do Arky fique flutuando sobre o jogo."
  - "Pra ele poder tocar e deslizar por você. No Android 13 ou
    mais, pode ser preciso antes: informações do app, menu de três
    pontos, permitir configurações restritas."
  - "Permita a captura de tela pra ele ver a loja. Depois abra a
    Loja Secreta e aperte Iniciar no painel do gatinho."
- Status do painel: "Abra a Loja Secreta no jogo e aperte
  Iniciar." (era minúsculo).
- Mensagens do Modo Seguro com maiúscula no começo das frases.
- Os alertas vermelhos ("⚠️ ainda não permitido" e "desligado,
  ative o Arkynho Boot na lista") agora ficam centralizados no
  cartão (gravity CENTER nos TextViews).
- Os títulos dos cartões continuam iguais ao template (com os
  emojis), e o "pra" informal foi mantido como na v2.3 — só a
  ortografia (maiúsculas e "Android"/"informações") foi corrigida.
- Versão: `versionName` 1.28 -> 1.29, `versionCode` 29 -> 30.
- Verificação: chaves/parênteses equilibrados; prévia da tela
  inicial refeita com os textos corrigidos e os alertas
  centralizados. Não compilado aqui (sem Android SDK na VM) —
  testar no Android Studio.

## Atualização 28 — 09/12/2026 (v2.28, ícone definitivo)

O Ronald enviou a imagem do ícone do aplicativo (gatinho azul
gordinho sobre fundo dourado com estrelas, castelos flutuantes e a
moldura dourada ornada) e disse que ela não será alterada de forma
alguma, somente sob autorização dele.
- O ícone do app (`ic_launcher.png`, 192x192) agora é essa imagem,
  usada inteira como foi enviada — a moldura dourada faz parte do
  desenho, então nada foi recortado nem teve o fundo removido.
- O gato de rabo grande continua como logo do cabeçalho da tela
  inicial e do painel (`cat_logo.png`). Só o ícone do launcher
  mudou.
- Regra: NÃO trocar o ícone de novo sem autorização expressa do
  Ronald. A imagem de referência é
  `workspace/user/files/1000822204_6_afqi.jpg`.
- Versão: `versionName` 1.29 -> 1.30, `versionCode` 30 -> 31.
- Verificação: ícone conferido visualmente ampliado (gato nítido
  e reconhecível em tamanho pequeno). Não compilado aqui (sem
  Android SDK na VM) — testar no Android Studio.

## Atualização 29 — 09/12/2026 (v2.29, painel alinhado como a referência)

O Ronald mandou o print do painel flutuante (botões cortados e
desalinhados, "Kyuu! Iniciar ..." com reticências) e a imagem de
como ele quer que fique, mais todos os arquivos separados para
ajustar.
- **Fundo do painel:** agora é a imagem do painel estrelado
  (`panel_bg.9.png`, 9-patch: céu estrelado e divisor fixos no
  topo, corpo azul-escuro estica). Substitui o gradiente
  azul-marinho com borda dourada.
- **Borda externa dos botões:** a moldura dourada ornada nova
  (`frame_btn.9.png`, 9-patch, centro transparente para o
  gradiente aparecer) substitui a moldura antiga, que deixava
  manchas brancas. Vale para os botões do painel e da tela
  inicial (o seletor `btn_gradient.xml` usa a moldura nova).
- **Botões cabendo em uma linha:** o painel ficou mais largo
  (320-360dp, era 300-320dp) e o texto dos botões passou de 12sp
  para 11sp, com menos preenchimento lateral — "Kyuu! Iniciar 🐾"
  e "espiar / olhar" agora cabem lado a lado sem reticências,
  como na referência.
- **Caixa de opções:** usa a borda azul simples (`opts_bg.9.png`).
- **Cabeçalho da tela inicial:** agora é o banner novo
  (`banner_title.png`, gatinho novo + "Arkynho Boot" em uma só
  imagem, largura total). O `cat_logo.png` (gato de rabo grande)
  continua como logo do painel flutuante.
- Versão: `versionName` 1.30 -> 1.31, `versionCode` 31 -> 32.
- Verificação: chaves/parênteses equilibrados; os 3 novos
  9-patches têm marcadores de esticar e de conteúdo; prévia do
  painel refeita com o fundo novo e os botões cabendo em uma
  linha. Não compilado aqui (sem Android SDK na VM) — testar no
  Android Studio.

## Atualização 30 — 09/12/2026 (v2.30, bordas diferentes por botão + barra de navegação)

O Ronald corrigiu: ele tinha enviado a borda do botão esquerdo
E a do botão direito (duas bordas diferentes), e a barra de
navegação para ser usada — na v2.29 eu tinha aplicado a mesma
borda dourada nos dois botões e mantido as abas antigas.
- **Botão esquerdo ("Kyuu! Iniciar"):** continua com a moldura
  dourada ornada (`frame_btn.9.png`).
- **Botão direito ("espiar / olhar"):** agora usa a borda azul
  simples (`frame_btn_blue.9.png`, 9-patch, centro transparente),
  com os novos desenhos `btn_gradient_look.xml` (normal e
  pressionado). Os dois botões agora têm bordas diferentes, como
  ele pediu.
- **Caixa de opções:** a borda azul não é mais o fundo dela —
  voltou ao preenchimento escuro simples (`pill(PANEL)`), porque
  aquela imagem é a borda do botão direito.
- **Barra de navegação:** a linha de abas agora é a imagem que o
  Ronald enviou (`tabbar.png`: engrenagem/opções, olho/ocultar,
  seta/sair, com os divisores dourados). Por cima dela ficam três
  áreas de toque invisíveis, com os pesos 35/39/26 para casar
  com a posição das abas na imagem. As abas antigas de emoji
  (`tabBtn`/`tabDivider`) foram removidas. Atenção: os rótulos
  estão gravados na imagem em pt-BR, então não traduzem mais.
- Versão: `versionName` 1.31 -> 1.32, `versionCode` 32 -> 33.
- Verificação: chaves/parênteses equilibrados; `frame_btn_blue`
  tem marcadores de 9-patch; `btn_gradient_look` (seletor, normal
  e pressionado) confere; prévia do painel refeita com as duas
  bordas diferentes e a barra de navegação. Não compilado aqui
  (sem Android SDK na VM) — testar no Android Studio.

## Atualização 31 — 09/12/2026 (v2.31, moldura dos cartões menor e como borda externa)

O Ronald disse que a borda quadrada ornada (a moldura dos
cartões da tela inicial) estava muito grande e pediu para
diminuir um pouco e usá-la como borda externa alinhada com a
borda.
- **Moldura menor:** `frame_card.9.png` refeita menor (540px,
  cantos de ~32dp em vez de ~46dp). Os núcleos brancos dos
  brilhos foram suavizados de novo.
- **Borda externa:** o preenchimento dos cartões passou para
  36dp (laterais e topo) e 32dp (embaixo), então a moldura fica
  como uma borda externa ao redor do conteúdo — títulos, textos
  e botões não são mais cobertos pela espada, pelas asas nem
  pelo gatinho dos cantos.
- Versão: `versionName` 1.32 -> 1.33, `versionCode` 33 -> 34.
- Verificação: chaves/parênteses equilibrados; prévia da tela
  inicial refeita com a moldura menor e o texto livre dos
  cantos. Não compilado aqui (sem Android SDK na VM) — testar
  no Android Studio.

## Atualização 32 — 10/12/2026 (v2.32, moldura como borda externa do painel)

O Ronald perguntou se o espaçamento do painel tinha sido
corrigido e se a última imagem (a moldura quadrada) tinha
sido colocada como borda externa fora do espaçamento do
painel. Na v2.31 isso só tinha sido feito nos cartões da
tela inicial — o painel ainda não tinha a moldura.
- **Painel com borda externa:** novo `panel_bg_framed.xml`
  (layer-list): a moldura quadrada ornada como borda externa
  ao redor de todo o painel flutuante, com o fundo estrelado
  (`panel_bg`) dentro dela, recuado 32dp.
- **Espaçamento:** o preenchimento do painel passou para
  42dp, então o conteúdo (logo, barra de navegação, status e
  botões) fica livre dos cantos da moldura (espada / asas /
  gatinho).
- **Largura:** o painel foi alargado para 340-380dp (era
  320-360dp) para devolver espaço ao conteúdo depois do
  recuo da moldura.
- Versão: `versionName` 1.33 -> 1.34, `versionCode` 34 -> 35.
- Verificação: chaves/parênteses equilibrados;
  `panel_bg_framed.xml` confere; prévia do painel refeita
  com a moldura como borda externa. Não compilado aqui (sem
  Android SDK na VM) — testar no Android Studio.

## Atualização 33 — 10/12/2026 (v2.33, moldura colada na borda externa do painel)

O Ronald pediu para deixar a imagem da moldura colada na
borda externa do painel, sem deixar espaçamento. Na v2.32 o
fundo estrelado estava recuado 32dp para dentro da moldura,
deixando uma faixa de espaço entre a moldura e o painel.
- **Moldura colada:** `panel_bg_framed.xml` foi invertido:
  agora o fundo estrelado (`panel_bg`) preenche todo o painel
  e a moldura quadrada fica colada por cima dele como borda
  externa, sem recuo e sem faixa de espaço. O centro
  transparente da moldura deixa o fundo estrelado aparecer;
  só a borda e os cantos (espada / asas / gatinho) ficam por
  cima.
- **Conteúdo:** o preenchimento do painel continua 42dp, para
  o conteúdo seguir livre dos cantos da moldura.
- Versão: `versionName` 1.34 -> 1.35, `versionCode` 35 -> 36.
- Verificação: chaves/parênteses equilibrados;
  `panel_bg_framed.xml` confere; prévia do painel refeita
  com a moldura colada, sem faixa. Não compilado aqui (sem
  Android SDK na VM) — testar no Android Studio.

## Atualização 34 — 10/12/2026 (v2.34, gatinho limpo no painel + moldura como borda externa de verdade)

O Ronald mandou o gatinho limpo de frente e o esboço
original do painel e disse que a imagem não estava
adicionada de acordo com o esboço, e que a imagem da borda
externa tinha ficado interna.
- **Gatinho no painel:** o cabeçalho do painel agora usa o
  gatinho limpo de frente (`cat_clean.png`, fundo branco
  removido, 912x755) no lugar do gato de rabo grande, como
  no esboço original. Um gatinho pequeno fica na ponta
  direita da linha do status, como no esboço. O gato de
  rabo grande (`cat_logo.png`) não é mais usado no painel
  e fica guardado no projeto caso o Ronald queira voltar
  com ele.
- **Borda externa de verdade:** a moldura agora é um
  contêiner externo de fato. A raiz do painel virou um
  `FrameLayout` com a moldura (`panel_frame_outer.xml`,
  preenchimento escuro + moldura), e o painel estrelado
  fica dentro dele, recuado 32dp — a moldura está FORA do
  painel, não desenhada dentro dele. O `panel_bg_framed.xml`
  (a camada colada da v2.33) foi removido por estar
  superado.
- Versão: `versionName` 1.35 -> 1.36, `versionCode` 36 -> 37.
- Verificação: chaves/parênteses equilibrados; `cat_clean`
  e `panel_frame_outer` conferem; prévia do painel refeita
  com o gatinho limpo e a moldura externa. Não compilado
  aqui (sem Android SDK na VM) — testar no Android Studio.

## Atualização 35 — 10/12/2026 (v2.35, moldura ajustada e responsiva)

O Ronald pediu as medidas para fazer a imagem da borda,
mandou uma moldura nova e pediu para ajustar. A moldura
nova já tinha a faixa limpa no meio das laterais, mas a
espada ainda descia 42% da altura, então não cabia no
painel.
- **Moldura ajustada:** os enfeites dos cantos (espada /
  asas / gatinho) foram reduzidos para caber em cantos de
  150x150 px (50 dp) e o meio de cada lateral ficou só com
  a borda fina dourada/azul. A moldura refeita
  (`frame_panel.9.png`, a partir de
  `1000822942_3_9uuz.png`) foi testada no painel curto
  (opções fechadas) e no painel alto (opções abertas): os
  cantos ficam intactos e as bordas esticam sem borrar.
  Agora ela é responsiva de verdade.
- **Painel:** a borda externa do painel passou a usar essa
  moldura ajustada (`panel_frame_outer.xml`). A margem do
  contêiner externo foi de 32 dp para 50 dp (tamanho dos
  cantos novos) e a largura do painel de 340-380 dp para
  380-420 dp, para o conteúdo não ficar apertado. A moldura
  quadrada (`frame_card`) continua nos cartões da tela
  inicial.
- Versão: `versionName` 1.36 -> 1.37, `versionCode` 37 -> 38.
- Verificação: chaves/parênteses equilibrados; a moldura
  ajustada foi renderizada nos dois tamanhos do painel sem
  distorção; prévia do painel refeita. Não compilado aqui
  (sem Android SDK na VM) — testar no Android Studio.

## Atualização 36 — 10/12/2026 (v2.36, proporções do painel)

O Ronald achou a imagem do painel v2.35 desproporcional.
Os cantos de 50 dp dominavam o painel e a largura de
380-420 dp o deixava esticado.
- **Moldura menor:** a moldura ajustada foi refeita com
  cantos de 108x108 px (36 dp) no lugar de 150x150 px
  (50 dp). A borda continua fina e os enfeites dos cantos
  ficam discretos, sem dominar o painel.
- **Painel:** a margem do contêiner externo voltou de
  50 dp para 36 dp e a largura do painel de 380-420 dp
  para 340-380 dp, com as proporções equilibradas.
- Versão: `versionName` 1.37 -> 1.38, `versionCode` 38 -> 39.
- Verificação: chaves/parênteses equilibrados; prévia do
  painel refeita com as novas proporções. Não compilado
  aqui (sem Android SDK na VM) — testar no Android Studio.

## Atualização 37 — 10/12/2026 (v2.37, gatinho fora do logo do painel)

O Ronald disse que, de acordo com a imagem modelo, o
gatinho tinha sido copiado para o logo onde não era para
colar.
- **Cabeçalho do painel:** o gatinho limpo grande saiu do
  cabeçalho — agora o cabeçalho é só o título "Arkynho
  Boot". O gatinho pequeno continua como enfeite na linha
  do status, e o pet animado continua na bolha flutuante.
- Versão: `versionName` 1.38 -> 1.39, `versionCode` 39 -> 40.
- Verificação: chaves/parênteses equilibrados; prévia do
  painel refeita sem o gatinho no logo. Não compilado aqui
  (sem Android SDK na VM) — testar no Android Studio.

## Atualização 38 — 10/12/2026 (v2.38, painel com a imagem completa do Ronald)

O Ronald mandou a imagem completa do painel e pediu para
ajustar o tamanho e usar os botões e as abas como áreas
clicáveis na própria imagem (não botões separados por cima).
- **Fundo do painel:** agora é a imagem completa dele
  (`panel_full.9.png`, 1184x863, 9-patch com a faixa do
  meio esticável para o painel crescer quando as opções
  abrem). A imagem já traz a moldura, o título, as abas,
  os gatinhos e os dois botões vazios — por isso o wrapper
  da moldura externa (`panel_frame_outer`) e a imagem da
  barra de abas (`tabbar`) saíram de uso.
- **Abas:** os rótulos (opções / ocultar / sair) estão na
  imagem; três áreas invisíveis sobre eles são os toques
  (opções, ocultar, sair).
- **Status:** o texto fixo da imagem é coberto por um
  quadro escuro com o status ao vivo, que continua
  atualizando (renovações, erros etc.).
- **Botões:** os dois botões são só o rótulo em azul
  escuro sobre o retângulo branco da imagem (sem fundo
  próprio). Rodando, o "Parar" fica vermelho.
- Versão: `versionName` 1.39 -> 1.40, `versionCode` 40 -> 41.
- Verificação: chaves/parênteses equilibrados; prévia do
  painel refeita com a imagem completa. Não compilado aqui
  (sem Android SDK na VM) — testar no Android Studio.

## Atualização 39 — 10/12/2026 (v2.39, cor dos botões do painel)

O Ronald pediu a cor dos dois botões do painel: o do Kyuu
azul celeste e o de olhar azul cinzento.
- **Botão esquerdo (Kyuu! Iniciar):** azul celeste
  (#6FC3E8) no lugar do branco, com a moldura dourada
  preservada.
- **Botão direito (espiar / olhar):** azul cinzento
  (#8FA3B5) no lugar do branco, com a moldura azul
  preservada.
- Os rótulos continuam em azul escuro, legíveis sobre as
  duas cores; rodando, o "Parar" fica vermelho.
- Versão: `versionName` 1.40 -> 1.41, `versionCode` 41 -> 42.
- Verificação: chaves/parênteses equilibrados; prévia do
  painel refeita com os botões coloridos. Não compilado aqui
  (sem Android SDK na VM) — testar no Android Studio.

## Atualização 40 — 10/12/2026 (v2.40, imagem do painel sem o texto do status)

O Ronald mandou a imagem completa do painel sem o texto do
status, como pedido — agora nada cobre o rabinho do gatinho
do logo.
- **Nova imagem:** `panel_full.9.png` refeito a partir da
  imagem sem o status (`1000823757_1_upzp.png`). Os botões
  foram coloridos de novo (o da esquerda azul celeste
  #6FC3E8, o da direita azul cinzento #8FA3B5).
- **Status ao vivo:** agora é só o texto branco direto na
  área vazia da imagem (fundo transparente, sem quadro
  escuro) — nada cobre o rabinho nem nenhum outro desenho.
- Versão: `versionName` 1.41 -> 1.42, `versionCode` 42 -> 43.
- Verificação: chaves/parênteses equilibrados; prévia do
  painel refeita com a imagem limpa. Não compilado aqui
  (sem Android SDK na VM) — testar no Android Studio.

## Atualização 41 — 10/12/2026 (v2.41, painel de execução com o mesmo design)

O Ronald mandou o print do painel em execução e pediu para
corrigir o de execução usando o mesmo design da imagem
completa.
- **Painel de execução:** agora usa a mesma imagem completa
  do painel (`panel_full.9.png`) — moldura, título, abas,
  gatinhos e rabinho — também enquanto o bot está rodando.
- **Botão "parar":** rodando, o botão esquerdo vira um
  botão vermelho sólido com texto branco
  (`btn_stop_red.xml`), por cima do botão azul celeste da
  imagem, para ficar claro que é o parar. Parado, ele volta
  a ser o texto azul escuro sobre o botão celeste.
- Versão: `versionName` 1.42 -> 1.43, `versionCode` 43 -> 44.
- Verificação: chaves/parênteses equilibrados; prévia do
  painel em execução refeita. Não compilado aqui (sem
  Android SDK na VM) — testar no Android Studio.

## Atualização 42 — 10/12/2026 (v2.42, contadores e quebra do texto no painel)

O Ronald notou que faltavam os contadores e que o texto do
status não quebrava dentro da borda interna do painel.
- **Contadores:** o painel já tinha os contadores no código
  (`refreshStats`: "renovações N" + ícones dos itens com as
  quantidades), mas a prévia de execução não os mostrava.
  A prévia foi refeita com os três contadores (marca-páginas,
  medalhas e corações). No app, a linha dos contadores
  ganhou as mesmas margens do status, para ficar dentro da
  borda interna.
- **Quebra do texto:** o status e os contadores tinham
  margem direita de só 14dp (ou nenhuma), então o texto
  chegava até a moldura. Agora os dois têm margem direita
  de 36dp (e esquerda de 68dp, livre do rabinho), então o
  texto quebra dentro da borda interna da imagem.
- Versão: `versionName` 1.43 -> 1.44, `versionCode` 44 -> 45.
- Verificação: chaves/parênteses equilibrados; prévia do
  painel em execução refeita com contadores e texto
  quebrado. Não compilado aqui (sem Android SDK na VM) —
  testar no Android Studio.

## Atualização 43 — 10/12/2026 (v2.43, sem o bichinho e contadores maiores)

O Ronald pediu para tirar o bichinho com estrelinha do
painel, melhorar os ícones dos contadores (estavam pequenos
e perto da borda) e manter o texto como está.
- **Bichinho removido:** o gatinho pequeno com bolha e
  estrelas do lado direito do painel saiu da imagem
  (`panel_full.9.png` refeito sem ele, com a área preenchida
  pelo fundo azul do painel). O gatinho do logo (canto
  superior esquerdo) e os gatinhos dourados da moldura
  continuam.
- **Contadores maiores:** os ícones dos contadores
  (marca-páginas, medalhas e corações) foram de 16dp para
  24dp no app, e a distância até os botões aumentou
  (margem superior da linha de botões de 8dp para 16dp).
- **Texto:** mantido como estava (status quebrando dentro
  da borda interna).
- Versão: `versionName` 1.44 -> 1.45, `versionCode` 45 -> 46.
- Verificação: chaves/parênteses equilibrados; prévia do
  painel em execução refeita sem o bichinho e com os
  contadores maiores. Não compilado aqui (sem Android SDK
  na VM) — testar no Android Studio.

## Atualização 44 — 10/12/2026 (v2.44, borda do parar e contadores centralizados)

O Ronald notou que a borda do botão "parar" estava
desalinhada com a imagem e pediu os ícones centralizados.
- **Borda do "parar":** o botão vermelho tinha a sua própria
  borda dourada, que nunca alinhava com a moldura dourada
  da imagem — ficavam duas bordas desencontradas. A borda
  própria saiu de `btn_stop_red.xml`: agora o botão é só o
  preenchimento vermelho, e a moldura dourada da imagem é
  a borda dele.
- **Contadores centralizados:** a linha das estatísticas
  (`stats`, com "renovações N" e os ícones) ganhou
  `gravity = CENTER`, então os contadores ficam
  centralizados no painel.
- Versão: `versionName` 1.45 -> 1.46, `versionCode` 46 -> 47.
- Verificação: chaves/parênteses equilibrados; prévia do
  painel em execução refeita sem a borda dupla e com os
  contadores centralizados. Não compilado aqui (sem Android
  SDK na VM) — testar no Android Studio.

## Atualização 45 — 10/12/2026 (v2.45, botões sobre o contorno e texto dentro da margem)

O Ronald avisou que a caixa de texto ainda passava a margem
da transparência.
- **Botões sobre o contorno:** a linha de botões usava peso
  1/1, então cada botão ficava com metade da largura do
  painel — bem mais largo que o retângulo do botão na
  imagem — e o fundo (vermelho do "parar") passava do
  contorno. Agora a linha usa as medidas da própria imagem:
  margem esquerda 15.4 | botão esquerdo 31.8 | vão 4.3 |
  botão direito 34.0 | margem direita 14.5, então cada
  botão cai exatamente sobre o seu contorno.
- **Texto dentro da margem:** a margem direita do status e
  dos contadores foi de 36dp para 48dp, para o texto ficar
  bem dentro da área transparente da imagem.
- Versão: `versionName` 1.46 -> 1.47, `versionCode` 47 -> 48.
- Verificação: chaves/parênteses equilibrados; prévia do
  painel em execução conferida. Não compilado aqui (sem
  Android SDK na VM) — testar no Android Studio.

## Atualização 46 — 10/12/2026 (v2.46, botões sem cobrir a margem central)

O Ronald avisou que ainda estava desalinhado e que não
deveria cobrir a margem central.
- **Largura certa:** a linha de botões voltou a usar as
  medidas exatas da imagem (esquerdo 31.8 | vão 4.3 |
  direito 34.0). Uma tentativa de estreitar os botões
  deixou azul celeste aparecendo dentro do contorno, então
  foi desfeita.
- **Altura certa:** o botão era mais alto que o retângulo
  da imagem (texto + 10dp de margem interna = ~36dp,
  contra ~32dp da imagem), então o fundo vermelho passava
  por cima e por baixo do contorno e cobria a margem. A
  margem interna vertical foi de 10dp para 8dp, e a altura
  do botão agora bate com a da imagem.
- Versão: `versionName` 1.47 -> 1.48, `versionCode` 48 -> 49.
- Verificação: chaves/parênteses equilibrados; prévia do
  painel em execução conferida (botões sobre o contorno,
  vão central livre). Não compilado aqui (sem Android SDK
  na VM) — testar no Android Studio.

## Atualização 47 — 10/12/2026 (v2.47, caixa de texto simétrica)

O Ronald explicou que o lado esquerdo da caixa de texto
estava ok, dentro da caixa da imagem, mas o lado direito
passava e ia até a borda da moldura.
- **Margem direita igual à esquerda:** a margem direita do
  status e dos contadores foi de 48dp para 68dp, igual à
  esquerda. A caixa de texto agora é simétrica e fica bem
  dentro da caixa da imagem, sem chegar na moldura.
- Versão: `versionName` 1.48 -> 1.49, `versionCode` 49 -> 50.
- Verificação: chaves/parênteses equilibrados; prévia do
  painel em execução conferida (texto dentro da caixa dos
  dois lados). Não compilado aqui (sem Android SDK na VM)
  — testar no Android Studio.

## Atualização 48 — 10/12/2026 (v2.48, tamanho da caixa de texto igual à imagem)

O Ronald mandou a imagem de como deve ficar e apontou que
o erro era o tamanho da caixa de texto.
- **Caixa proporcional:** a caixa de texto usava margens
  fixas em dp (68dp), que mudam de proporção conforme a
  largura do painel (20% num painel de 340dp, 17,9% num de
  380dp) — por isso o tamanho ficava errado no aparelho.
  Agora a caixa é proporcional, igual à linha de botões:
  18,9% | 62,2% | 18,9%, e mantém o tamanho da imagem em
  qualquer largura de painel.
- **Texto preenchendo a caixa:** o status tinha 10dp de
  margem interna nas laterais, então a área de texto era
  20dp mais estreita que a caixa e quebrava diferente. A
  margem interna lateral saiu (0dp) e o texto preenche a
  caixa inteira.
- Versão: `versionName` 1.49 -> 1.50, `versionCode` 50 -> 51.
- Verificação: chaves/parênteses equilibrados; prévia do
  painel em execução conferida contra a imagem do Ronald.
  Não compilado aqui (sem Android SDK na VM) — testar no
  Android Studio.

## Atualização 49 — 10/12/2026 (v2.49, correção de compilação no OverlayService)

O Ronald encontrou um erro ao compilar: "argument type
mismatch" no parâmetro `onTap`.
- **Causa:** o `bigBtn` ganhou o parâmetro `bgRes` depois
  do `onTap` (v2.30), então o `onTap` deixou de ser o
  último parâmetro. A chamada do botão iniciar usava o
  lambda solto no fim (`bigBtn(...) { toggleRun() }`), que
  passou a cair no `bgRes` (Int) em vez do `onTap`.
- **Correção:** o lambda agora é passado explicitamente
  como `onTap`: `bigBtn(tr("start"), ACCENT, { toggleRun() })`.
  As outras chamadas com lambda no fim (`check`, `tabHit`)
  estão certas, porque nelas o lambda é o último parâmetro.
- Versão: `versionName` 1.50 -> 1.51, `versionCode` 51 -> 52.
- Verificação: chaves/parênteses equilibrados. Não compilado
  aqui (sem Android SDK na VM) — confirmar no Android Studio.

## Atualização 50 — 10/12/2026 (v2.50, tela inicial: logo + nome e botões compactos)

O Ronald mandou o print da tela inicial e apontou que
estava tudo errado: o botão fora da borda, a moldura
ornamentada dentro do botão, e o banner no lugar do logo
com o nome.
- **Cabeçalho:** o banner saiu. Voltou o layout pedido: o
  gatinho de rabo grande (`cat_logo.png`) centralizado no
  topo e, abaixo dele, a imagem do nome "Arkynho Boot"
  (`title_text.png`), centralizada. O `banner_title.png`
  continua no projeto, sem uso.
- **Botões:** a moldura ornamentada (`frame_btn.9.png`)
  era o fundo do botão — esticada no tamanho do botão, os
  cantos enormes dominavam e o botão parecia gigante e fora
  da borda. A moldura saiu do fundo do botão: agora é uma
  pílula compacta, gradiente azul com uma borda dourada
  simples de 2dp (`btn_gradient_normal/pressed.xml`), como
  no modelo. A margem interna vertical foi de 12dp para
  10dp.
- Versão: `versionName` 1.51 -> 1.52, `versionCode` 52 -> 53.
- Verificação: chaves/parênteses equilibrados; os dois
  drawables de botão conferidos como XML; prévia da tela
  inicial refeita. Não compilado aqui (sem Android SDK na
  VM) — testar no Android Studio.

## Atualização 51 — 10/12/2026 (v2.51, tela inicial: logo menor, nome limpo, botões e cartões com borda externa)

O Ronald mandou um novo print da tela inicial com 5
correções.
- **Logo menor:** o gatinho de rabo grande estava muito
  grande. A altura no cabeçalho foi de 120dp para 90dp.
- **Nome limpo:** a imagem do nome "Arkynho Boot"
  (`title_text.png`) tinha um halo/brilho branco ao redor
  das letras (o fundo branco original vazando nas bordas),
  que no fundo escuro parecia uma borda estranha e deixava
  o nome feio. A imagem foi refeita a partir da original:
  o contorno dourado das letras foi usado como barreira
  para separar as letras do fundo, o brilho foi removido
  e as letras ficaram sólidas (creme com contorno dourado)
  com borda limpa no escuro. Os contadores das letras
  (A, B, o) continuam transparentes e as estrelinhas
  foram preservadas.
- **Botões com borda externa:** os botões dos cartões
  agora usam a moldura ornamentada (`frame_btn.9.png`)
  como borda externa de verdade — a moldura fica atrás
  do botão, maior que ele, e o botão (pílula azul, mesmo
  tamanho de antes) fica dentro dela com 10dp nas laterais
  e 6dp em cima/embaixo. A moldura não é mais o fundo do
  botão. Os botões ficaram 8dp mais estreitos de cada
  lado, como pedido. O botão de idioma e os da caixa de
  diálogo continuam com o gradiente simples, sem moldura.
- **Cartão com borda externa:** a moldura dourada do
  cartão estava desenhada como fundo junto com o
  preenchimento escuro, e as linhas douradas ficavam
  ~7-10dp para dentro da borda do cartão, com o azul
  escuro aparecendo por fora delas. O preenchimento
  escuro (`card_bg.xml`) agora tem 10dp de recuo em
  todos os lados, então ele fica dentro das linhas
  douradas e a moldura é o elemento mais externo do
  cartão.
- **Títulos:** centralizados, sem a numeração "1.", "2.",
  "3.". O título do cartão 2 virou "Ativar ajuda do
  Guardião" e o do cartão 3 "Kyuu! Começar" (pt e en);
  a numeração foi retirada em todos os 21 idiomas. Os
  textos dos corpos já estavam com a ortografia corrigida
  (v2.27) e não mudaram.
- Versão: `versionName` 1.52 -> 1.53, `versionCode` 53 -> 54.
- Verificação: chaves/parênteses equilibrados em
  `MainActivity.kt`; `card_bg.xml` conferido como XML;
  títulos conferidos em `Lang.kt`, `LangMore.kt` e
  `LangMore2.kt` (sem numeração restante); prévia da tela
  inicial refeita. Não compilado aqui (sem Android SDK na
  VM) — testar no Android Studio.

## Atualização 52 — 10/12/2026 (v2.52, tela inicial: nova borda de botão, novo nome, novo logo, botão de idioma mais estreito)

O Ronald mandou 3 imagens novas e pediu para trocar as
bordas dos botões, o nome e o logo. As bordas das caixas
de diálogo (cartões) NÃO foram mexidas — ele disse que
estão perfeitas e pediu para não tocar mais nelas.
- **Nova borda de botão:** a moldura ornamentada dos
  botões foi trocada pela imagem nova que ele mandou
  (moldura dourada/branca/azul, cantos arredondados e
  recortes laterais, `frame_btn_gold.9.png`). A aplicação
  continua a mesma da v2.51, como ele pediu: a moldura
  é uma borda EXTERNA de verdade — fica atrás do botão,
  maior que ele, e o botão (pílula azul) fica dentro
  dela. A moldura não é o fundo do botão. O arquivo
  antigo (`frame_btn_short.9.png`) ficou no projeto sem
  uso.
- **Novo nome:** a imagem do nome "Arkynho Boot"
  (`title_text.png`) foi trocada pela nova que ele
  mandou — letras creme com contorno marrom escuro e
  estrelinhas douradas. O fundo cinza texturizado foi
  removido (as manchas cinzas ao redor das letras eram
  bolsões de fundo fechados pelo brilho dourado, por
  isso a remoção foi por cor, não por inundação a
  partir da borda). O nome ficou limpo no fundo escuro.
- **Novo logo:** o gatinho do cabeçalho (`cat_logo.png`)
  foi trocado pelo novo que ele mandou — gatinho
  redondo e fofo, sem o rabo grande que ocupava muito
  espaço. O fundo cinza foi removido. O tamanho no
  cabeçalho continua 90dp de altura.
- **Texto do botão 2:** "abrir configurações de
  acessibilidade" foi encurtado para "abrir
  configurações" (pt) e "open settings" (en), como
  pedido. Nos outros idiomas o texto continua o mais
  longo (correto, só mais comprido). Os outros botões
  ("permitir", "Kyuu! Chamar o Arky") já estavam com
  a ortografia certa.
- **Botão de idioma mais estreito:** o botão de idioma
  estava ocupando a largura toda e parecia muito
  grande. Agora ele tem 44dp de margem de cada lado,
  ficando com a mesma largura dos botões dos cartões
  (44dp = 36dp do recuo do cartão + 8dp da margem do
  botão) e alinhado com eles. Continua com o gradiente
  simples, sem moldura.
- Versão: `versionName` 1.53 -> 1.54, `versionCode` 54 -> 55.
- Verificação: chaves/parênteses equilibrados em
  `MainActivity.kt`; `frame_btn_gold.9.png` conferido
  como 9-patch (marcas de estiramento e conteúdo);
  textos conferidos em `Lang.kt`; prévia da tela
  inicial refeita. Não compilado aqui (sem Android SDK na
  VM) — testar no Android Studio.

## Atualização 53 — 10/12/2026 (v2.53, tela inicial: nome sem manchas, borda do botão responsiva, pet mais perto do nome)

O Ronald testou a v2.52 no celular e pediu 3 ajustes.
O resto está OK e não foi mexido.
- **Nome sem manchas:** a imagem do nome que ele mandou
  já tinha fundo transparente (alpha 0 no fundo, 84% da
  imagem). Na v2.52 eu converti para RGB e fiz remoção
  por cor, o que recriou o fundo cinza e deixou as
  manchas bege ao redor das letras. Agora a imagem
  original é usada como está, com o alpha nativo, só
  recortada para o conteúdo (`title_text.png` 1240x337).
  Nada de remoção por cor. O nome fica limpo no escuro,
  só as letras e as estrelinhas.
- **Borda do botão responsiva:** a moldura
  (`frame_btn_gold.9.png`) estava desproporcional porque
  o 9-patch esticava só uma faixa pequena na vertical
  (20px esticando 3.85x), o que deformava os cantos e
  empurrava o recorte lateral para baixo. Agora a faixa
  de estiramento vertical é o meio inteiro
  (y 12-88, centrada no recorte, que fica no centro
  quando estica) e a moldura foi refeita a partir do
  alpha nativo da imagem original. Além disso o botão
  ficou 2dp mais rente à moldura em cima/embaixo
  (recuo 8dp -> 6dp), então a moldura acompanha o
  tamanho do botão sem esticar demais. O tamanho do
  botão azul não mudou.
- **Pet mais perto do nome:** o nome agora usa a imagem
  recortada (sem o espaço transparente em cima), e a
  imagem do nome foi puxada 16dp para cima (margem
  superior negativa), então o gatinho e o nome ficam
  bem mais próximos. O tamanho do pet não mudou (90dp).
- Versão: `versionName` 1.54 -> 1.55, `versionCode` 55 -> 56.
- Verificação: chaves/parênteses equilibrados em
  `MainActivity.kt`; `frame_btn_gold.9.png` conferido
  como 9-patch (marcas de estiramento e conteúdo);
  `title_text.png` conferido (alpha nativo, fundo
  transparente); prévia da tela inicial refeita. Não
  compilado aqui (sem Android SDK na VM) — testar no
  Android Studio.

## Atualização 54 — 10/12/2026 (v2.54, tela inicial: borda na escala do botão, maiúsculas/minúsculas)

O Ronald disse que a v2.53 ficou perfeita, só pediu 2
ajustes. O resto não foi mexido.
- **Borda na escala do botão:** a moldura externa
  estava correta nas proporções, mas folgada demais ao
  redor do botão (20dp mais larga e 12dp mais alta que
  a pílula). O recuo do botão dentro da moldura foi
  reduzido (laterais 10dp -> 6dp, em cima/embaixo 6dp ->
  4dp), então a moldura agora fica mais rente à pílula,
  na escala do botão. O tamanho da pílula azul não
  mudou.
- **Maiúsculas/minúsculas:** em todo o texto da tela
  inicial, a diferenciação entre maiúscula e minúscula
  foi arrumada nos títulos, nas descrições, nos botões
  e nos alertas (vermelho/verde), usando o cartão 3
  ("Kyuu! Começar") como modelo — ele estava correto e
  NÃO foi mexido. Títulos agora em formato de título
  (palavras principais com maiúscula); botões com
  maiúscula; alertas começando com maiúscula.
  - Cartão 1: título "Arky Flutuando sobre o Jogo";
    botão "Permitir"; alerta vermelho "⚠️ Ainda não
    permitido"; alerta verde "Permitido".
  - Cartão 2: título "Ativar Ajuda do Guardião";
    botão "Abrir Configurações"; alerta vermelho
    "Desligado, ative o Arkynho Boot na lista"; alerta
    verde "Ligado".
  - Cartão 3: sem alteração ("Kyuu! Começar",
    "Kyuu! Chamar o Arky").
  - Em inglês também: títulos e botões em formato de
    título, alertas com maiúscula inicial, e o começo
    das frases das descrições com maiúscula. O subtítulo
    ("renovador da loja secreta do epic seven") continua
    em minúsculas, como no modelo original — o Ronald
    disse que o resto está perfeito.
- Versão: `versionName` 1.55 -> 1.56, `versionCode` 56 -> 57.
- Verificação: chaves/parênteses equilibrados em
  `MainActivity.kt`; textos conferidos em `Lang.kt`
  (cartão 3 sem alteração); prévia da tela inicial
  refeita. Não compilado aqui (sem Android SDK na VM) —
  testar no Android Studio.

## Atualização 55 — 10/12/2026 (v2.55, tela inicial: borda mais rente ao botão)

O Ronald testou a v2.54 no celular e disse que a escala
da borda do botão está quase perfeita, só pediu ajustar
mais um pouco. O resto não foi mexido.
- **Borda mais rente:** o recuo do botão dentro da
  moldura foi reduzido mais 2dp (laterais 6dp -> 4dp,
  em cima/embaixo 4dp -> 2dp), então a moldura agora
  fica bem colada na pílula azul. O tamanho da pílula
  não mudou.
- Versão: `versionName` 1.56 -> 1.57, `versionCode` 57 -> 58.
- Verificação: chaves/parênteses equilibrados em
  `MainActivity.kt`; prévia da tela inicial refeita.
  Não compilado aqui (sem Android SDK na VM) — testar
  no Android Studio.

## Atualização 56 — 10/12/2026 (v2.56, tela inicial: borda alinhada ao botão)

O Ronald testou a v2.55 no celular e disse que a borda
está quase alinhada, só falta um pouco mais. O resto
não foi mexido.
- **Borda alinhada:** o recuo do botão dentro da
  moldura foi reduzido mais 1dp (laterais 4dp -> 3dp,
  em cima/embaixo 2dp -> 1dp), então a moldura agora
  fica encostada na pílula azul, sem folga. O tamanho
  da pílula não mudou.
- Versão: `versionName` 1.57 -> 1.58, `versionCode` 58 -> 59.
- Verificação: chaves/parênteses equilibrados em
  `MainActivity.kt`; prévia da tela inicial refeita.
  Não compilado aqui (sem Android SDK na VM) — testar
  no Android Studio.

## Atualização 57 — 10/12/2026 (v2.57, tela inicial: borda lateral alinhada)

O Ronald testou a v2.56 no celular e disse que a borda
de cima e de baixo entrou em alinhamento, mas a esquerda
e a direita ainda falta pouco. O resto não foi mexido.
- **Borda lateral:** o recuo lateral do botão dentro da
  moldura foi reduzido mais 1dp (laterais 3dp -> 2dp);
  em cima/embaixo continua 1dp (já alinhado). A moldura
  agora fica encostada na pílula azul dos quatro lados.
  O tamanho da pílula não mudou.
- Versão: `versionName` 1.58 -> 1.59, `versionCode` 59 -> 60.
- Verificação: chaves/parênteses equilibrados em
  `MainActivity.kt`; prévia da tela inicial refeita.
  Não compilado aqui (sem Android SDK na VM) — testar
  no Android Studio.

## Atualização 58 — 10/12/2026 (v2.58, tela inicial: borda externa removida)

O Ronald pediu para remover a imagem da borda externa
dos botões e finalizar essa etapa. O resto não foi
mexido.
- **Borda removida:** a moldura dourada/branca/azul
  (`frame_btn_gold.9.png`) foi retirada dos botões dos
  cartões. Os botões voltam a ser só a pílula azul com
  o filete dourado simples (como no botão de idioma e
  como era na v2.50). A função `framedButton()` foi
  removida e o arquivo da imagem foi apagado do
  projeto — não há mais nenhuma referência a ele.
- Versão: `versionName` 1.59 -> 1.60, `versionCode` 60 -> 61.
- Verificação: chaves/parênteses equilibrados em
  `MainActivity.kt`; nenhuma referência restante a
  `frame_btn_gold` ou `framedButton`; prévia da tela
  inicial refeita. Não compilado aqui (sem Android SDK
  na VM) — testar no Android Studio.

## Atualização 59 — 10/12/2026 (v2.59, tela inicial: responsividade)

O Ronald disse que a etapa da tela inicial está OK e
pediu para ajustar a responsividade e finalizar. O resto
não foi mexido.
- **Responsividade:** o conteúdo da tela inicial agora
  nunca passa de 440dp de largura e fica centralizado.
  No celular normal (menos de 440dp) não muda nada:
  continua ocupando a largura toda. No tablet, no modo
  paisagem ou num celular bem largo, os cartões e os
  botões não se espalham de ponta a ponta — ficam
  compactos e centralizados, como no celular. A tela
  continua rolando normalmente e o preenchimento
  lateral menor em celular estreito (menos de 360dp)
  foi mantido.
- Versão: `versionName` 1.60 -> 1.61, `versionCode` 61 -> 62.
- Verificação: chaves/parênteses equilibrados em
  `MainActivity.kt`; prévia da tela inicial refeita
  (celular e tablet). Não compilado aqui (sem Android
  SDK na VM) — testar no Android Studio.

## Atualização 60 — 10/12/2026 (v2.60, painel flutuante: 4 problemas graves)

O Ronald testou o painel flutuante no celular e relatou 4
problemas sérios, com prints. Todos corrigidos aqui.
- **1. Imagem exageradamente alongada:** o 9-patch
  (`panel_full.9.png`) tinha a faixa vertical de
  esticamento em y 345-586, que cortava o gatinho do
  logo (ele vai até y ~420). Quando o painel crescia,
  a parte de baixo do gato esticava junto e ele virava
  uma mancha branca comprida. A faixa agora é só o
  meio vazio (y 450-580, abaixo do gato e acima dos
  botões): só o azul vazio estica, o gato, o título,
  as abas, os botões e a moldura nunca distorcem.
- **2. Nenhum botão funcionando:** as áreas de toque
  estavam desalinhadas com a imagem. As abas
  (opções/ocultar/sair) ficavam ~20dp abaixo dos
  rótulos da imagem (o espaçador do topo era 96dp e
  os rótulos estão a ~93dp do topo), então o toque
  caía no vazio. O espaçador agora é 72dp e as abas
  ficam centradas nos rótulos. Os botões de baixo
  também estavam desalinhados (o texto caía abaixo
  dos retângulos da imagem).
- **3. Fundo branco deveria ser transparente:** a
  imagem do painel tinha o fundo branco nas margens
  (entre a moldura dourada e o painel azul, e abaixo
  dos botões), que aparecia como uma caixa branca
  sobre o jogo. A imagem foi refeita em RGBA: o
  branco do fundo agora é transparente (só o fundo —
  o pelo branco do gatinho, o título e os detalhes
  foram preservados, verificados pixel a pixel). Os
  botões continuam azul-céu e azul-acinzentado, e o
  gatinho pequeno com bolha do lado direito foi
  removido de novo (como na v2.43, com o fundo
  preenchido pela cor do painel e bordas suavizadas
  para não aparecer retângulo).
- **4. Textos não aparecendo:** os rótulos dos botões
  (texto azul-escuro) caíam abaixo dos retângulos da
  imagem, sobre o fundo azul-escuro — invisíveis — e
  os toques erravam os botões. A linha de botões
  agora tem margem inferior de 44dp: os botões da
  imagem ficam 44dp acima da borda inferior do
  painel (a moldura de baixo, medido na imagem), e
  os rótulos caem exatamente sobre os retângulos
  (azul-céu e cinza-azulado), onde o texto escuro
  aparece. A margem superior do status foi de 26dp
  para 6dp e a da linha de botões de 16dp para 8dp,
  para tudo subir para o lugar certo.
- Versão: `versionName` 1.61 -> 1.62, `versionCode` 62 -> 63.
- Verificação: chaves/parênteses equilibrados em
  `OverlayService.kt`; marcadores do 9-patch
  conferidos (esticamento x 236-947, y 450-580);
  transparência verificada (gato/título/botões
  opacos, fundo transparente); prévia do painel
  refeita. Não compilado aqui (sem Android SDK na
  VM) — testar no Android Studio e no celular.

## Atualização 61 — 10/12/2026 (v2.61, painel flutuante: redução drástica)

O Ronald disse que o painel precisa de uma redução
drástica, que os botões não funcionam, e que isso
acontece ao abrir o painel depois da tela inicial.
Ele também relatou que, ao fechar o jogo, a tela
do nada expandiu.
- **Expansão / tamanho:** o conteúdo do painel
  (`panel`, o LinearLayout com abas, status e
  botões) estava com altura MATCH_PARENT dentro do
  `root` (que é WRAP_CONTENT). Num overlay do
  WindowManager, ao girar a tela (jogo em paisagem
  -> tela inicial em retrato, quando o jogo fecha),
  o MATCH_PARENT resolvia para a altura total da
  tela e o `root` embrulhava ESSA altura — o painel
  expandia de repente e tomava a tela toda. Agora o
  painel é WRAP_CONTENT na altura: ele tem só a
  altura do conteúdo (cabeçalho + abas + status +
  botões), e o fundo (9-patch) acompanha. É a
  redução drástica pedida: o painel deixa de
  esticar até a tela toda e volta a ser compacto.
  Nada mais foi mexido no layout (largura e
  alinhamentos da v2.60 mantidos).
- Versão: `versionName` 1.62 -> 1.63, `versionCode` 63 -> 64.
- Verificação: chaves/parênteses equilibrados em
  `OverlayService.kt`; prévia do painel (v2.60)
  continua válida (o painel compacto é o mesmo).
  Não compilado aqui (sem Android SDK na VM) —
  testar no Android Studio e no celular, abrindo o
  painel depois da tela inicial e fechando o jogo.

## Atualização 62 — 10/12/2026 (v2.62, painel flutuante: redução drástica)

O Ronald mandou um print do painel sobre o jogo e
disse que está muito grande e para reduzir isso
drasticamente. Os botões também não estavam
funcionando ao abrir o painel depois da tela inicial.
- **Redução drástica:** a largura do painel foi de
  340-380dp para 280-320dp (num celular comum fica
  em ~300dp, antes ~340dp). A altura acompanha, pois
  o conteúdo escala com a largura: o painel fica
  bem menor sobre o jogo e não cobre mais quase a
  tela toda em paisagem. Todos os alinhamentos foram
  recalculados para a nova largura (medidos na
  imagem): espaçador do topo 72dp -> 64dp (abas
  continuam centradas nos rótulos), barra de abas
  40dp -> 36dp, margem superior do status 6dp ->
  5dp, margem superior da linha de botões 8dp ->
  7dp, margem inferior da linha de botões 44dp ->
  39dp (os rótulos continuam caindo exatamente
  sobre os retângulos da imagem). O texto dos
  botões foi de 12sp para 11sp para caber nos
  botões mais estreitos ("Kyuu! Iniciar" e "espiar
  / olhar"). A correção da v2.61 (painel com altura
  WRAP_CONTENT, sem expandir ao girar a tela) foi
  mantida.
- Versão: `versionName` 1.63 -> 1.64, `versionCode` 64 -> 65.
- Verificação: chaves/parênteses equilibrados em
  `OverlayService.kt`; prévia do painel refeita na
  nova largura. Não compilado aqui (sem Android SDK
  na VM) — testar no Android Studio e no celular.

## Atualização 63 — 10/12/2026 (v2.63, painel flutuante: redução drástica 2)

O Ronald mandou outro print do painel sobre o jogo
e disse que continua muito grande. O painel precisa
ser drasticamente menor e não pode estender por
toda a tela ao executar.
- **Redução drástica (de novo):** a largura do
  painel foi de 280-320dp para 260-300dp (num
  celular comum fica em ~280dp, antes ~340dp na
  v2.60). A altura acompanha, pois o conteúdo
  escala com a largura. Todos os alinhamentos foram
  recalculados para a nova largura (medidos na
  imagem): espaçador do topo 64dp -> 60dp (abas
  continuam centradas nos rótulos), barra de abas
  36dp -> 34dp, margem superior da linha de botões
  7dp -> 6dp, margem inferior da linha de botões
  39dp -> 36dp (os rótulos continuam caindo
  exatamente sobre os retângulos da imagem). O
  texto dos botões foi de 11sp para 10sp para caber
  nos botões mais estreitos.
- **A área de opções não estica mais o painel:**
  a altura dela foi de 45% para 30% da altura da
  tela. Quando ela abre (tocando em "opções", ou
  tocando em Iniciar sem um valor válido de pedras)
  o painel cresce bem menos e rola por dentro, em
  vez de estender por toda a tela. A correção da
  v2.61 (painel com altura WRAP_CONTENT, sem
  expandir ao girar a tela) foi mantida.
- Versão: `versionName` 1.64 -> 1.65, `versionCode` 65 -> 66.
- Verificação: chaves/parênteses equilibrados em
  `OverlayService.kt`; prévia do painel refeita na
  nova largura. Não compilado aqui (sem Android SDK
  na VM) — testar no Android Studio e no celular.

## Atualização 64 — 10/12/2026 (v2.64, painel flutuante: reestruturação — proporção travada, botões reais, transparência limpa)

O Ronald pediu para reestruturar o painel em vez de
só ajustar tamanho/resolução: travar a proporção,
limpar a transparência e separar o fundo dos
controles, com botões reais e alinhamento relativo.
- **Proporção travada e centralizado:** o painel
  agora tem tamanho FIXO com a proporção da arte
  original (imagem 1184x863, altura = largura *
  863/1184, ~1.37). O fundo é um PNG comum
  (panel_full.png), NÃO um 9-patch: ele preenche o
  painel exatamente e nunca estica, então o gatinho
  do logo, a moldura e os mascotes nunca deformam.
  A largura é um percentual da tela com limite em
  dp (43% da largura, entre 320dp e 350dp; num
  celular comum ~344dp). Na primeira abertura o
  modal nasce CENTRALIZADO na tela (antes nascia no
  canto superior esquerdo); depois ele lembra onde o
  usuário o arrastou. Todos os alinhamentos são
  PROPORCIONAIS à largura do painel (fração dela),
  então funcionam em qualquer resolução ou
  proporção de tela sem recalcular nada.
- **Botões reais:** as abas opções / ocultar /
  sair agora são TextViews de verdade (texto branco
  em negrito, clickable=true, OnClickListener
  individual, ellipsize), numa barra horizontal
  (LinearLayout) ancorada logo abaixo do
  cabeçalho/Arkynho, recuada das bordas (esquerda
  25,3% e direita 11,3% da largura) para ficar
  sobre a faixa das abas sem cobrir o rabo do
  gatinho nem a moldura. Os rótulos embutidos na
  imagem foram apagados (preenchidos com o azul do
  painel), então não há rótulo duplicado. Os botões
  "parar" / "espiar / olhar" continuam sendo
  TextViews reais com OnClickListener próprio, com
  texto em tamanho proporcional à largura e uma
  margem inferior proporcional, e um espaçador
  flexível empurra a linha de botões para o fundo
  do painel.
- **Transparência limpa:** a imagem foi refeita a
  partir da original limpa: o gatinho pequeno com
  balão foi removido (preenchimento suave), os
  rótulos das abas foram apagados, e o fundo branco
  virou transparente com a margem direita limpa
  (qualquer resíduo escuro entre o painel azul e a
  moldura dourada foi removido, mantendo só a
  moldura). O pelo branco do gatinho do logo foi
  protegido e continua opaco. Não há mais faixa ou
  bloco escuro sobre a transparência.
- **Opções:** quando as opções abrem, o painel
  cresce (altura livre) e o fundo troca para um
  9-patch de expansão (panel_bg_expand.9.png), que
  estica só o meio vazio; quando fecham, ele volta
  ao tamanho fixo e ao PNG comum. O status agora
  tem no máximo 2 linhas (11sp, espaçamento
  apertado) para caber na altura fixa.
- Versão: `versionName` 1.65 -> 1.66, `versionCode` 66 -> 67.
- Verificação: chaves/parênteses equilibrados em
  `OverlayService.kt`; imagem verificada pixel a
  pixel (rabo do gatinho opaco, faixa das abas sem
  texto embutido, margem direita limpa, botões com
  as cores certas); prévia do painel refeita.
  Não compilado aqui (sem Android SDK na VM) —
  testar no Android Studio e no celular.

## Atualização 65 — 10/12/2026 (v2.65, painel flutuante: layout um pouco menor)

O Ronald testou a v2.64 e pediu para diminuir um
pouco o layout, e relatou que nada estava
funcionando (botões/ab as sem resposta aparente).
- **Layout menor:** a largura do painel passou de
  43% da tela (320-350dp, ~344dp num celular
  comum) para 38% (290-320dp, ~304dp num celular
  comum) — cerca de 12% menor. A altura continua
  travada na proporção da arte (largura *
  863/1184), então o painel continua sem esticar.
- **Conteúdo ajustado para caber no painel menor:**
  o status passou de 11sp para 10sp (ainda 2
  linhas, espaçamento apertado, padding 1dp); o
  preenchimento vertical dos botões de 6dp para
  4dp; a margem inferior da linha de botões de
  0.12 para 0.11 da largura. Com isso o conteúdo
  (abas + status + botões) continua cabendo
  inteiro dentro da altura fixa, sem cortar a
  linha de botões no fundo — que era o risco de
  os botões ficarem sem resposta se ficassem
  parcialmente fora da janela.
- Versão: `versionName` 1.66 -> 1.67, `versionCode` 67 -> 68.
- Verificação: chaves/parênteses equilibrados em
  `OverlayService.kt`; prévia do painel refeita
  no tamanho novo. Não compilado aqui (sem
  Android SDK na VM) — testar no Android Studio
  e no celular, e confirmar que as abas e os
  botões respondem ao toque.

## Atualização 66 — 10/12/2026 (v2.66, painel flutuante: correção do congelamento)

O Ronald testou a v2.65 e relatou que o painel
continua sem nenhuma função e agora está
congelado (não responde a toque nem a arrastar).
- **Causa provável:** na v2.64 eu travei a altura
  da JANELA do overlay (rootParams.height =
  panelH, valor fixo em pixels). Isso congelou o
  overlay: o painel aparecia, mas a janela não
  recebia toques e não atualizava. A altura fixa
  direta na janela foi removida.
- **Correção:** a altura fixa (proporção da arte)
  agora fica no PAINEL (o LinearLayout interno,
  com altura panelH), e a janela do overlay volta
  a ser WRAP_CONTENT na altura — ela apenas
  envolve o painel de altura fixa. O resultado
  visual é o mesmo (painel com a proporção
  travada, sem esticar, centralizado, botões
  reais), mas o WindowManager dimensiona a
  janela do jeito normal, sem congelar. Quando as
  opções abrem, a altura do PAINEL (não da
  janela) vira WRAP_CONTENT e o fundo troca para
  o 9-patch de expansão; quando fecham, o painel
  volta à altura fixa e ao PNG comum.
- **Importante:** antes de instalar, feche o
  Arkynho Boot por completo (force o fechamento
  do app, se preciso) para descartar qualquer
  janela antiga presa na tela; uma janela de
  overlay de uma execução anterior pode ficar
  visível mas sem responder. Depois instale a
  v2.66 e abra o painel.
- Versão: `versionName` 1.67 -> 1.68, `versionCode` 68 -> 69.
- Verificação: chaves/parênteses equilibrados em
  `OverlayService.kt`; nenhuma referência restante
  a altura fixa de janela. Não compilado aqui (sem
  Android SDK na VM) — testar no Android Studio
  e no celular: arrastar o painel pelo topo,
  tocar em opções / ocultar / sair e nos botões
  de baixo.

## v2.67 (2026-12-10) — painel refeito do zero, com imagens separadas
- O painel da imagem completa foi DELETADO e refeito do zero, com imagens
  separadas e botões reais, sobre a estrutura do projeto original (itu's bot),
  que funcionava. A raiz É o painel (LinearLayout, sem FrameLayout por cima,
  sem imagem de fundo completa, sem proporção fixa). O fundo é um painel
  programático (azul escuro + borda dourada de 2dp); o cabeçalho é a imagem
  do gatinho (cat_idle_01) + a imagem do título (title_text); as abas
  (opções / ocultar / sair) e os botões de baixo são TextViews reais com
  fundo pill próprio (azul-céu #6FC3E8 para Kyuu, cinza-azulado #8FA3B5 para
  olhar) e OnClickListener próprio. Nada é sobreposição sobre um bitmap, então
  não há alinhamento para sair do lugar nem imagem para esticar.
- Janela WRAP_CONTENT (altura acompanha o conteúdo): abrir as opções só
  mostra a lista, sem trocar fundo nem altura.
- Largura fixa de 300dp, centralizada na horizontal; posição salva ao arrastar.
- Arquivos deletados do projeto: panel_full.png, panel_bg_expand.9.png.
- A TELA INICIAL (MainActivity) NÃO foi tocada — idêntica à v2.66.
- Não compilado aqui (sem Android SDK na VM) — testar no Android Studio e no
  celular: arrastar o painel pelo cabeçalho, tocar em opções / ocultar / sair
  e nos botões de baixo; confirmar a versão "Arkynho Boot v1.69" no rodapé.

## v2.68 (2026-12-10) — estrutura do painel a partir da imagem do frame
- Ronald enviou a imagem do frame (1000822232_0_v7id.png, 1184x863 — já é
  o tamanho original do painel do projeto, não precisou redimensionar):
  faixa de céu estrelado em cima, divisor dourado, e uma área escura vazia
  embaixo. Virou o fundo do painel como 9-patch (panel_frame.9.png):
  só o meio escuro vazio estica (x 400-550, y 400-700), então o céu, o
  divisor e os cantos nunca deformam. O conteúdo continua sendo views reais
  (v2.67): o cabeçalho (gatinho + título) fica na faixa do céu, as abas /
  status / botões ficam na área escura abaixo do divisor.
- A TELA INICIAL (MainActivity) NÃO foi tocada.
- Não compilado aqui (sem Android SDK na VM) — testar no Android Studio e no
  celular: arrastar o painel pelo cabeçalho, tocar em opções / ocultar / sair
  e nos botões de baixo; confirmar a versão "Arkynho Boot v1.70" no rodapé.

## v2.69 (2026-12-10) — painel menor
- Largura do painel reduzida de 300dp para 260dp (cerca de 72% da largura
  de um celular comum, era 83%). A altura acompanha o conteúdo (~206dp
  fechado). O resto não mudou: mesmo frame, mesmos botões reais.
- A TELA INICIAL (MainActivity) NÃO foi tocada.
- Não compilado aqui (sem Android SDK na VM) — testar no celular e confirmar
  a versão "Arkynho Boot v1.71" no rodapé da tela inicial.

## v2.70 (2026-12-10) — painel ainda menor
- Largura do painel reduzida de 260dp para 220dp (cerca de 61% da largura
  de um celular comum). Para caber, o cabeçalho ficou menor (gatinho 40dp,
  título 36dp), as abas foram para 10sp, os botões de baixo para 11sp e os
  contadores para 11sp. O resto não mudou: mesmo frame, mesmos botões reais.
- A TELA INICIAL (MainActivity) NÃO foi tocada.
- Não compilado aqui (sem Android SDK na VM) — testar no celular e confirmar
  a versão "Arkynho Boot v1.72" no rodapé da tela inicial.

## v2.71 (2026-12-10) — largura proporcional à tela (versão adaptada)
- Implementada a versão adaptada da ideia do Ronald (58% + proporção,
  sem XML/ConstraintLayout): a largura do painel agora é 58% do LADO MENOR
  da tela, limitada a 180-260dp. Num celular comum dá ~209dp; num tablet
  trava em 260dp. Usar o lado menor mantém o painel compacto no retrato
  e na paisagem (58% só da altura estouraria no retrato e daria ~281dp na
  paisagem). A altura continua acompanhando o conteúdo (WRAP_CONTENT):
  a proporção exata 1.372 não cabe nessas larguras porque o conteúdo
  precisa de ~194dp de altura (o que forçaria ~266dp de largura); em vez
  disso o 9-patch estica só o meio escuro vazio, sem deformar céu,
  divisor ou cantos. Mantidos o FLAG_NOT_TOUCH_MODAL (o jogo continua
  recebendo toques fora do painel) e os botões reais.
- A TELA INICIAL (MainActivity) NÃO foi tocada.
- Não compilado aqui (sem Android SDK na VM) — testar no celular e confirmar
  a versão "Arkynho Boot v1.73" no rodapé da tela inicial.

## v2.72 (2026-12-10) — layout completo (arkynho_boot_base) com as configurações do Ronald
- Ronald enviou a imagem completa do painel (arkynho_boot_base.png,
  1184x863, proporção 1.372) e a configuração (XML ConstraintLayout com
  Guidelines + Kotlin com altura 60% da tela e proporção da imagem).
  Análise: o XML/ConstraintLayout não entra como está (o projeto não tem
  res/layout nem essa dependência — o mesmo resultado foi feito em Kotlin);
  o fitXY só não distorce porque o container tem a mesma proporção da
  imagem; 60% da altura sozinho estouraria no retrato e daria ~296dp de
  largura na paisagem; faltava o FLAG_NOT_TOUCH_MODAL (sem ele o painel
  bloquearia os toques no jogo); e a altura fixa da janela cortaria as
  opções. Implementado em Kotlin, sem XML:
  * A imagem preenche o painel (fitXY, sem distorção — o painel tem a
    proporção 1.372 da imagem).
  * Abas como áreas clicáveis INVISÍVEIS sobre os rótulos da imagem
    (Guidelines dele: vertical 33-44%; opções 31-50%, ocultar 50-69%,
    sair 69-85%).
  * Botões de baixo como rótulos reais sobre os retângulos brancos da
    imagem (esquerdo 15-47% / 71-82%, direito 51-85% / 70-82%), texto
    escuro 10sp.
  * Status/contadores em texto na área vazia do meio (x 8-66%, y 45-70%),
    sem cobrir o gatinho de bolha da direita; texto 10sp, status máx. 2
    linhas.
  * Arrastar pela faixa do céu (y 0-30%).
  * Tamanho: largura 58% do lado menor da tela (240-260dp), altura =
    largura / 1.372. O piso de 240dp é o mínimo para "Kyuu! Iniciar" /
    "espiar / olhar" caberem nos retângulos estreitos da imagem com 10sp
    legível — um painel menor precisaria de rótulos curtos ("Iniciar" /
    "olhar") ou texto minúsculo. A janela acompanha o conteúdo
    (WRAP_CONTENT); as opções abrem ABAIXO do painel da imagem.
  * Arquivo panel_frame.9.png removido (não é mais usado).
- A TELA INICIAL (MainActivity) NÃO foi tocada.
- Não compilado aqui (sem Android SDK na VM) — testar no celular: arrastar
  pelo topo, tocar nas abas (opções / ocultar / sair) e nos botões de baixo;
  confirmar a versão "Arkynho Boot v1.74" no rodapé da tela inicial.

## v2.73 (2026-12-10) — botões Kyuu! / Espiar fiéis às bordas da imagem
- Botões de baixo agora são botões de verdade que preenchem 100% do
  interior dos retângulos brancos da imagem: a borda dourada da imagem é
  a base externa e o botão (cor + rótulo) cobre todo o interior dela.
  O raio dos cantos foi medido na imagem e é calculado a partir da altura
  do painel, para ficar fiel em qualquer tamanho:
  * Kyuu! (esquerdo): azul-céu #6FC3E8, borda ARREDONDADA — o retângulo
    da imagem tem raio de ~21% da sua altura.
  * Espiar (direito): azul-acinzentado #8FA3B5, RETANGULAR com as pontas
    levemente arredondadas — raio de ~9% da altura.
  * Rodando, o botão vira "parar" vermelho com a MESMA forma arredondada
    do Kyuu! (só muda a cor). O drawable btn_stop_red não é mais usado
    (o raio de 14dp dele é bem mais redondo que o botão da imagem).
- Rótulos: iniciar agora é só "Kyuu!" e olhar agora é só "Espiar"
  (antes "Kyuu! Iniciar 🐾" e "espiar / olhar" / "olhar"). O botão
  Espiar mantém esse nome com as opções abertas ou fechadas. Texto 11sp.
- A TELA INICIAL (MainActivity) NÃO foi tocada.
- Não compilado aqui (sem Android SDK na VM) — testar no celular: os
  botões devem aparecer com as cores dentro das bordas douradas da imagem;
  confirmar a versão "Arkynho Boot v1.75" no rodapé da tela inicial.

## v2.74 (2026-12-10) — bichinho removido, layout igual à imagem de referência
- Ronald enviou a imagem do painel rodando como referência (status em 2
  linhas, "renovações 2", ícones dos 3 itens com contagens, botões
  parar / espiar) + os 3 ícones dos itens, e pediu para tirar o bichinho
  ao lado do texto e montar igual à primeira imagem.
  * O gatinho de bolha foi REMOVIDO da imagem do painel (preenchimento
    com o azul escuro do fundo, seguindo o gradiente local e com as bordas
    suavizadas — o meio agora é uma área escura limpa). Os 3 ícones
    enviados são os mesmos que o projeto já tem (item_bookmark,
    item_mystic_medal, item_friendship, transparentes, 128x128) — não
    foi preciso trocar nada.
  * O painel agora é um LinearLayout vertical com a imagem como fundo
    9-patch (panel_base.9.png): só o meio escuro vazio estica, então o
    céu, as abas, os botões e a moldura nunca deformam. A altura acompanha
    o conteúdo (WRAP_CONTENT) — a proporção fixa 1.372 não cabia o status
    + contadores com texto legível num painel compacto, porque a faixa do
    meio da imagem tem só ~26% da altura.
  * Status centralizado em largura total (10sp, máx. 3 linhas — a 11sp a
    primeira linha de um status longo quase encostava nas bordas), depois
    "renovações N" em dourado e a fileira de ícones com contagens,
    exatamente como na imagem de referência.
  * As abas continuam como áreas clicáveis invisíveis e os botões Kyuu! /
    Espiar continuam preenchendo 100% dos retângulos brancos da imagem.
  * O arquivo arkynho_boot_base.png (imagem plana) foi removido — só o
    9-patch é usado agora.
- A TELA INICIAL (MainActivity) NÃO foi tocada.
- Não compilado aqui (sem Android SDK na VM) — testar no celular: o meio
  do painel deve estar limpo (sem o gatinho), com o status centralizado,
  "renovações N" e os 3 ícones com contagens; confirmar a versão
  "Arkynho Boot v1.76" no rodapé da tela inicial.

## v2.75 (2026-12-10) — texto do status dentro da margem da caixa central
- Ronald notou que o texto do status parecia fugir levemente da margem da
  caixa central da imagem. Verificação: a caixa azul interna ocupa só
  ~90% da largura do painel (x 4,7%-95,2% da imagem), mas o status e os
  contadores estavam em largura total — uma linha longa quase encostava
  nas bordas da caixa. Correção: o status e os contadores agora têm
  18dp de margem de cada lado (a área de texto fica bem dentro da caixa
  central) e o status passou para 9sp, para as linhas manterem uma margem
  clara da borda da caixa. Os contadores continuam em 11sp.
- A TELA INICIAL (MainActivity) NÃO foi tocada.
- Não compilado aqui (sem Android SDK na VM) — testar no celular e
  confirmar a versão "Arkynho Boot v1.77" no rodapé da tela inicial.

## v2.76 (2026-12-10) — lado direito do painel limpo (borda branca restaurada)
- Ronald circulou o lado direito do painel no print e pediu a correção.
  Verificação: ao remover o gatinho de bolha, o preenchimento tinha
  apagado também a borda branca vertical da moldura (x ~1065-1095, branca
  em toda a altura do painel) e, na tentativa de recuperar o degradê, o
  preenchimento puxou a cor dourada da moldura — deixando uma mancha
  escura / bege no lado direito, exatamente a área circulada. Correção:
  a remoção foi refeita do zero a partir da imagem original: o meio agora
  é azul escuro uniforme até x~1065 e a borda branca vertical da moldura
  foi restaurada (x 1065-1095 em branco puro), como na imagem original.
  Sem mancha, sem faixa escura e sem listras.
- O texto do status continua com 18dp de margem de cada lado (9sp) e os
  contadores em 11sp, bem dentro da caixa central.
- A TELA INICIAL (MainActivity) NÃO foi tocada.
- Não compilado aqui (sem Android SDK na VM) — testar no celular e
  confirmar a versão "Arkynho Boot v1.78" no rodapé da tela inicial.

## v2.77 (2026-12-10) — imagem limpa do Ronald (sem o gatinho, sem retoque)
- Ronald enviou a imagem do painel já sem o gatinho de bolha
  (`1000824924_0_689m.png`, 1184x863), com o fundo limpo no lugar dele.
  O 9-patch do painel (panel_base.9.png) agora foi gerado direto dessa
  imagem — sem nenhum retoque manual aqui, então não há mais mancha,
  faixa escura ou listra no lado direito. A borda branca da moldura
  está intacta.
- O texto do status continua com 18dp de margem de cada lado (9sp) e os
  contadores em 11sp, bem dentro da caixa central.
- A TELA INICIAL (MainActivity) NÃO foi tocada.
- Não compilado aqui (sem Android SDK na VM) — testar no celular e
  confirmar a versão "Arkynho Boot v1.79" no rodapé da tela inicial.

## v2.78 (2026-12-10) — ícone do marcador centralizado (terceira imagem)
- Ronald pediu para arrumar a terceira imagem (o marcador que ele enviou,
  `1000821700_3_1n37.webp`): a arte estava descentralizada no canvas
  (deslocada -16,5px para a esquerda e +46,5px para baixo, com espaço em
  branco sobrando em cima e à direita) e com fundo branco. Correção: o
  fundo branco foi removido (transparente), a arte foi recortada e
  centralizada no canvas 128x128 (conteúdo 112px, centro 63,5/63,5 —
  igual aos outros dois ícones), e o `item_bookmark.png` do projeto foi
  substituído por essa versão corrigida. Agora os três ícones da fileira
  ficam alinhados.
- A TELA INICIAL (MainActivity) NÃO foi tocada.
- Não compilado aqui (sem Android SDK na VM) — testar no celular e
  confirmar a versão "Arkynho Boot v1.80" no rodapé da tela inicial.

## v2.79 (2026-12-10) — botões mais brilhantes + ícone do marcador corrigido
- Ronald pediu cores mais brilhantes nos botões do painel:
  * Kyuu! (parado): azul-céu #6FC3E8 -> #38BDF8 (mais vivo e brilhante).
  * Espiar: azul-acinzentado #8FA3B5 -> #64B5F6 (azul bem mais vivo).
  * parar (rodando): vermelho #D6455A -> #FF5252 (vermelho bem mais vivo).
  O texto escuro no Kyuu!/Espiar e o texto branco no parar continuam
  legíveis sobre as cores novas.
- Inclui a correção da v2.78 (não entregue antes): o ícone do marcador
  que o Ronald enviou estava descentralizado no canvas (com espaço em
  branco sobrando em cima e à direita) e com fundo branco — o fundo foi
  removido (transparente) e a arte foi centralizada no 128x128, igual
  aos outros dois ícones, e o `item_bookmark.png` foi substituído.
- A TELA INICIAL (MainActivity) NÃO foi tocada.
- Não compilado aqui (sem Android SDK na VM) — testar no celular e
  confirmar a versão "Arkynho Boot v1.81" no rodapé da tela inicial.

## v2.80 (2026-12-10) — coração verde centralizado (terceira imagem)
- Ronald perguntou se o espaço no coração verde tinha sido corrigido.
  Esclarecimento: a "terceira imagem" é o coração verde (terceiro ícone
  da fileira do painel: marcador, medalha, coração) — na v2.79 eu tinha
  corrigido o marcador, que também estava descentralizado na imagem
  enviada, mas o coração era o que ele queria. Correção agora: o coração
  verde que ele enviou (`1000821745_1_x4ua.png`) estava deslocado para
  baixo no canvas (margem de cima 14px, de baixo 7px) e com fundo branco.
  O fundo branco foi removido (transparente) e a arte foi centralizada
  no 128x128 (centro 63,5/63,5, igual aos outros dois ícones), e o
  `item_friendship.png` foi substituído. Agora os três ícones ficam
  alinhados, sem espaço sobrando.
- A TELA INICIAL (MainActivity) NÃO foi tocada.
- Não compilado aqui (sem Android SDK na VM) — testar no celular e
  confirmar a versão "Arkynho Boot v1.82" no rodapé da tela inicial.

## v2.81 (2026-12-10) — folga para contagens de até 4 dígitos
- Ronald perguntou se o espaçamento da contagem cabia até 4 dígitos em
  cada item. Medição: com 4 dígitos em cada um dos 3 itens, a fileira
  ocupava ~198dp dos 204dp disponíveis — cabia, mas com só 6dp de folga.
  Ele autorizou o ajuste. Correção: os ícones dos itens passaram de 24dp
  para 20dp e o intervalo entre os itens de 3 espaços para 2. Agora 4
  dígitos em cada item ocupam ~179dp (folga de 25dp) e cabem com folga;
  os contadores continuam em 11sp (legíveis). A linha "renovações N"
  também cabe fácil com 4 dígitos (~95dp).
- A TELA INICIAL (MainActivity) NÃO foi tocada.
- Não compilado aqui (sem Android SDK na VM) — testar no celular e
  confirmar a versão "Arkynho Boot v1.83" no rodapé da tela inicial.

## v2.82 (2026-12-10) — botões explicitamente na frente da moldura
- Ronald perguntou se os botões parar/iniciar e espiar estavam atrás da
  moldura do layout e pediu para corrigir. Eles já eram botões de verdade
  desenhados por cima do fundo (a moldura dourada é só o fundo aparecendo
  ao redor deles), mas agora a ordem ficou explícita e garantida no
  código: `startBtn.bringToFront()` e `lookBtn.bringToFront()` colocam
  cada botão por último na ordem de desenho do painel, então nada no
  painel pode pintar por cima deles nem roubar o toque. Nenhuma mudança
  visual — só a garantia de que eles ficam na frente e clicáveis.
- A TELA INICIAL (MainActivity) NÃO foi tocada.
- Não compilado aqui (sem Android SDK na VM) — testar no celular: tocar
  em Kyuu!/parar e em Espiar e confirmar que respondem; confirmar a
  versão "Arkynho Boot v1.84" no rodapé da tela inicial.

## v2.83 (2026-12-10) — layout de opções com template e rolagem invisível
- Ronald enviou o template de fundo das opções
  (`1000821869_1_qvjb.png`, 786x1279) e pediu: usar como fundo e
  adicionar uma barra de rolagem INVISÍVEL, para que as configurações
  que não couberem na imagem possam ser acessadas rolando para cima e
  para baixo.
- Implementação: o template virou 9-patch
  (`options_bg.9.png`, 688x1184 recortado da moldura, cantos brancos
  transparentes, estica só o meio em degradê, conteúdo a partir de
  baixo do cabeçalho céu/divisória). Ele é o fundo do ScrollView, então
  a moldura fica fixa enquanto as configurações rolam dentro dela. A
  barra de rolagem foi desligada (`isVerticalScrollBarEnabled = false`):
  a lista continua rolando pelo toque, mas sem nenhuma barra visível.
- Altura das opções: proporção do template na largura do painel
  (240dp -> ~413dp), limitada a 55% da altura da tela para painel +
  opções caberem. A caixa de opções não pinta mais o fundo azul
  programático nem o padding próprio — o 9-patch já afasta as
  configurações da moldura.
- A TELA INICIAL (MainActivity) NÃO foi tocada. O painel parado/rodando
  está em PAUSA (Ronald não consegue testar no momento).
- Não compilado aqui (sem Android SDK na VM) — testar no celular:
  abrir as opções, confirmar o template e rolar a lista; confirmar a
  versão "Arkynho Boot v1.85" no rodapé da tela inicial.

## v2.84 (2026-12-10) — opções: banner no topo, ortografia, ícones sem espaço em branco
- Ronald aprovou o template (v2.83) e pediu mais ajustes nas opções:
  (1) corrigir a ortografia e diferenciar maiúsculas/minúsculas;
  (2) tirar os espaços em branco das figuras dos itens (marca-páginas,
  medalha mística, moeda/pedra celeste, coração); (3) aumentar a imagem
  de pedras celestes para o tamanho exato das outras; (4) adicionar a
  imagem do banner no canto superior, igual ao layout parar/rodando.
- Ortografia (só pt-BR, caixa de frase): "Marca-páginas da aliança",
  "Medalhas místicas", "Pontos de amizade", "Pedras celestes", "Parar
  antes (opcional)", "Deixe vazio para não ter meta", "Ajuste automático
  da tela", "Jogo ocupa a tela toda", "Modo celular lento", "Modo
  seguro", "Mais devagar, pausas mais longas, sessões de 90 minutos com
  10 minutos de descanso", "Marca-páginas", "Medalhas". O espanhol não
  foi tocado (ex.: "parar antes (opcional)" continua igual em espanhol).
- Ícones: os 4 (marca-páginas, medalha, pedra celeste, coração) foram
  renormalizados — arte de 112px para 120px no canvas 128x128, margem
  cai de 8px para 4px, todos com o mesmo tamanho visual e sem espaço em
  branco sobrando. A pedra celeste era a menor (96px de largura) e
  cresceu para 107px.
- Pedras celestes: o ícone ao lado do texto passou de 16dp para 24dp,
  o tamanho exato dos outros ícones.
- Banner: a imagem enviada (1000821872, 1740x544) virou
  `options_banner.png` (960x297, fundo branco removido por flood-fill,
  cauda do gato preservada) e fica fixa no topo das opções, sobre o céu
  do template, sem rolar — igual ao painel parar/rodando. O fundo branco
  foi removido; sem isso aparecia uma faixa branca embaixo do banner.
- Código enviado por Ronald (ArkynhoOpcoesOverlay): analisado e NÃO
  adotado. Motivos: ele cria uma janela de overlay separada (as opções
  hoje abrem abaixo do painel, na mesma janela); usa FIT_XY no template
  (esticaria e deformaria o céu/cantos, o que o 9-patch evita); usa só
  Switch (não cabe os campos de número de pedras e metas); usa
  FLAG_NOT_FOCUSABLE (impediria digitar nos campos); e a função
  adicionarZonaToqueInvisivel não compilaria (usa `context` fora de
  escopo) nem é chamada. A estrutura atual já é responsiva (largura 58%
  do menor lado, alturas proporcionais, dp/sp, 9-patch, teto de 55% da
  tela), então funciona em qualquer celular Android 13+ sem esse código.
  O que o código dele pedia de visual (banner no topo, rolagem
  invisível, margens proporcionais) foi feito na estrutura atual.
- A TELA INICIAL (MainActivity) NÃO foi tocada. O painel parado/rodando
  está em PAUSA (Ronald não consegue testar no momento).
- Não compilado aqui (sem Android SDK na VM) — testar no celular:
  abrir as opções, confirmar o banner no topo, os textos com maiúsculas
  e os ícones; confirmar a versão "Arkynho Boot v1.86" no rodapé.
