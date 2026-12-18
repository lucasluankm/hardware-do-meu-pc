# Hardware do meu PC — APK Android

Aplicativo Android para acompanhar o hardware do meu PC: peças, o que está
bom, o que pede atenção, opções de upgrade, ficha completa, diagnóstico e
uma checklist de verificações.

É a versão instalável do app que nasceu no Muse. A v2.0 traz a
repaginação aprovada: papel creme clarinho fixo, tela principal como
**mapa do gabinete** (etiquetas apontando cada peça, toque abre a foto
grande e a ficha), carimbos verde/amarelo/vermelho e ícone novo
(gabinete de frente em fundo escuro, 3 fans em linha vermelha fina com
bolinha azul). Reproduz as mesmas quatro abas — **Hardware**, **Upgrades**,
**Detalhes** e **Atualizações** — com os mesmos textos, dados, fotos dos
modelos das peças, ranking de placas (Tom's Hardware), seção
"Sua fonte aguenta?" e checklist de verificações (9 itens desde a v1.3).

## Como funciona

- **Offline por padrão.** Interface, dados e imagens vão embutidos no APK
  (`assets/`). A internet só é usada na verificação de atualizações:
  automática e silenciosa ao abrir o app (só avisa se houver versão nova;
  atualizado, sem internet ou erro = silêncio total) ou manual, pelo botão
  **Buscar atualizações**.
- **Checklist persistente.** As marcações ficam em `localStorage` no
  WebView, então sobrevivem a fechar o app e a atualizar por cima. Na
  v1.3, a verificação do monitor virou dois itens (cabo DisplayPort e
  144 Hz no Windows; total 9): a chave antiga foi mantida para o item
  dos 144 Hz, então quem já tinha marcado continua marcado, e o item
  novo do cabo entra desmarcado. Chaves que não existem mais são
  descartadas ao carregar.
- **Compartilhar a ficha (v1.3).** Botão na aba Detalhes, junto à ficha
  completa, que abre a folha de compartilhamento do Android com um
  texto listando as peças. O texto é fixo no código nativo
  (`SPEC_TEXT` em `MainActivity.java`); o JavaScript só pede para
  compartilhar, sem enviar texto nenhum.
- **Atualizações pelo GitHub Releases.** Ao abrir, o app consulta em
  silêncio (sem travar a abertura) e, se houver versão nova, mostra o
  diálogo de atualização; tocar em "Não" fecha e não incomoda de novo
  naquela abertura. O botão na aba Atualizações faz a mesma consulta na
  hora, respondendo nos dois casos. A consulta é à última release pública de
  [`lucasluankm/hardware-do-meu-pc`](https://github.com/lucasluankm/hardware-do-meu-pc)
  e compara a tag com a versão instalada:
  - sem nenhuma release publicada → mensagem amigável explicando;
  - já na versão mais recente → "Você já está na versão mais recente.";
  - versão nova com asset `.apk` → diálogo
    "Tem uma versão nova. Gostaria de atualizar?" (Sim/Não); Sim baixa o
    APK mostrando o progresso e abre o instalador do Android;
  - sem internet ou erro qualquer → mensagem amigável em português,
    sem erro técnico cru;
  - se faltar a permissão de instalar aplicativos, o app explica e oferece
    abrir a tela de configurações do Android.

## Estrutura

```
hardware-do-meu-pc-apk-src/
├── AndroidManifest.xml          # pacote com.lucas.hardware, permissões mínimas
├── assets/
│   ├── index.html               # interface inteira (HTML/CSS/JS, sem framework)
│   └── img/                     # fotos dos modelos das 8 peças + miniaturas transparentes das 3 placas candidatas
├── src/com/lucas/hardware/
│   ├── MainActivity.java        # WebView + ponte mínima de atualização
│   ├── ApkProvider.java         # entrega só o APK baixado ao instalador
│   └── VersionCompare.java      # comparação de versões (testável na JVM)
├── res/mipmap-*/ic_launcher.png # ícone em 5 densidades
├── tools/make-icon.py           # gera o ícone (gabinete de frente, fans vermelhas)
├── tools/make-thumbs.py         # miniaturas transparentes das placas (a partir de tools/img-originais/)
├── tests/VersionCompareTest.java
├── build.sh                     # build completo sem Gradle
└── hardware-release.keystore    # chave de assinatura (NUNCA publicar)
```

## Decisões técnicas

- **Java puro + WebView, sem Gradle**, seguindo o padrão dos meus outros
  APKs: `aapt2 → javac → d8 → zipalign → apksigner`. A interface é um único
  HTML com CSS/JS próprios, sem framework e sem fontes externas (fontes do
  sistema), para funcionar 100% offline e manter o APK pequeno (~0,8 MB).
- **Papel creme clarinho fixo** (v2.0), mesmo com o aparelho em tema
  escuro, como na versão aprovada. A tela principal é o mapa do gabinete
  e cabe sem rolagem; a barra de abas mantém a coluna de "Atualizações"
  mais larga que as outras e trocar de aba sempre volta ao topo.
- **Ponte JS↔nativo mínima e fechada.** O JavaScript só pode chamar
  `checkUpdates()`, `downloadUpdate(url)`, `openInstallSettings()` e
  `shareSpec()` (sem argumentos; o texto compartilhado é fixo no
  nativo).
  O endpoint da API do GitHub é fixo no código nativo (não vem do JS) e o
  download só aceita asset `.apk` das releases deste repositório; nos
  redirecionamentos, apenas hosts oficiais de download do GitHub
  (`github.com`, `objects.githubusercontent.com`,
  `release-assets.githubusercontent.com`), sempre HTTPS.
- **Instalação sem FileProvider do AndroidX.** Um `ContentProvider`
  próprio (`ApkProvider`, não exportado) expõe somente o arquivo baixado
  em `cache/updates` para o instalador, com canonicalização de caminho.
- **Permissões mínimas:** `INTERNET` (só para a verificação de
  atualizações) e `REQUEST_INSTALL_PACKAGES` (abrir o instalador ao
  atualizar por cima).
- **Miniaturas das placas sem fundo.** As fotos das candidatas na aba
  Upgrades são PNGs pequenos ao lado do nome, com o fundo branco removido
  por flood fill (`tools/make-thumbs.py`, originais em
  `tools/img-originais/`), então se fundem ao card nos temas claro e
  escuro, sem retângulo destoante.
- **Assinatura consistente.** O APK é assinado com uma chave própria deste
  app (`hardware-release.keystore`, nesta pasta e fora de qualquer
  publicação — ver `.gitignore`). Usar sempre a mesma chave é o que permite
  instalar a versão nova por cima mantendo os dados. **Nunca suba o
  `.keystore` para o GitHub** e guarde uma cópia de backup fora do PC:
  sem ela, futuras versões não instalam por cima.
- **Nenhuma informação pessoal de compra** no app: só hardware, opções de
  upgrade e diagnóstico, como na versão limpa aprovada.

## Como buildar

Pré-requisitos (em `~/workspace/tools`, os mesmos dos outros APKs):

- JDK 17 → `~/workspace/tools/jdk`
- Android platform 34 → `~/workspace/tools/android-sdk/platforms/android-34`
- Android build-tools 34.0.0 → `~/workspace/tools/android-sdk/build-tools/34.0.0`

```bash
./build.sh
```

O script confere a consistência da versão, roda o teste de comparação de
versões, builda, assina e verifica o APK, entregando em
`~/workspace/your_files/hardware-do-meu-pc-apk/HardwareDoMeuPC-v<VERSÃO>.apk`
(o destino pode mudar com a variável `OUT_DIR`).

Para regenerar o ícone (precisa de Python + Pillow):

```bash
python3 tools/make-icon.py
```

## Como publicar uma versão nova (para o botão funcionar)

1. **Suba a versão** (o `build.sh` confere se batem):
   - `VERSION_NAME`/`VERSION_CODE` no `build.sh` (ou por variável de
     ambiente) — `VERSION_CODE` sempre maior que o anterior;
   - `APP_VERSION` em `assets/index.html`;
   - `android:versionName`/`android:versionCode` no `AndroidManifest.xml`
     (o manifesto vence as flags do aapt2 — o `build.sh` confere os dois).
   O Java não tem constante de versão: lê a versão instalada do Android.
2. Atualize os textos que mudaram e adicione a entrada nova no histórico
   da aba Atualizações (`assets/index.html`).
3. Rode `./build.sh` e teste o APK no aparelho.
4. No GitHub, crie uma **release** no repositório
   `lucasluankm/hardware-do-meu-pc` com:
   - **tag** no formato `vX.Y` (ex.: `v1.1`), maior que a versão instalada;
   - o **APK gerado anexado como asset**, com nome terminando em `.apk`
     (o padrão `HardwareDoMeuPC-v1.1.apk` é o preferido pelo app).
5. Pronto: quem tocar em **Buscar atualizações** numa versão anterior vê o
   diálogo de atualização, baixa e instala por cima, mantendo a checklist.

Observações:

- A primeira release pode ser a própria `v1.0`: nesse caso o botão responde
  "Você já está na versão mais recente." para quem já tem a v1.0.
- Release marcada como *pre-release* ou *draft* não aparece como
  "latest" na API — publique como release normal.
- Se a tag for maior mas não houver asset `.apk`, o app avisa que a versão
  nova ainda não tem o arquivo para instalar.

## Limitações conhecidas

- A verificação automática acontece uma vez por abertura do app (sem
  serviço em segundo plano nem notificações). Quem tocar em "Não" no aviso
  só é perguntado de novo na próxima abertura — ou na hora, pelo botão.
- O download da atualização não retoma de onde parou se a internet cair;
  é só tocar no botão de novo (o APK tem menos de 1 MB).
