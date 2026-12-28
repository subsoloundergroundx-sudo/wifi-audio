# HANDOFF — Wi-Fi Audio (leia isto primeiro)

> Próxima conversa com o Claude: leia este arquivo e siga a seção "Próximos passos".
> Idioma com o usuário: português (Brasil). Ele pediu que tudo seja feito na nuvem
> (GitHub Actions). Nada de build local. Ele também é o único que tem a credencial do GitHub.

## Objetivo

Dois apps Android no mesmo repositório, na mesma rede Wi-Fi:

- **Celular** (`app/`, na raiz): controle remoto. Pareia com a TV, manda stream URLs e comandos
  de play/pause/volume. Gerado pelo Google AI Studio. Ainda NÃO está validado (ver abaixo).
- **TV** (`tv-app/`): receptor. Anuncia `_wifiaudio._tcp` via NSD, mostra um PIN de 4 dígitos,
  aceita pareamento e toca o áudio com Media3/ExoPlayer.

A TV Philips é Android TV. O usuário vai instalar o APK via ADB pela rede (`adb connect IP:5555`).

## Contrato entre celular e TV (já implementado nos dois lados)

- Descoberta: mDNS/NSD, tipo `_wifiaudio._tcp`, porta **8765** (a TV anuncia).
- `POST /api/pair` `{pin, deviceName}` → `{token, tvName}`. PIN de 4 dígitos mostrado na TV.
- Todos os demais endpoints exigem `Authorization: Bearer <token>`:
  - `POST /api/play` `{url, position, quality, title, artist}`
  - `POST /api/control` `{action: play|pause|stop|seek|next|previous, positionMs}`
  - `POST /api/volume` `{level 0-100, muted}`
  - `GET /api/status`, `POST /api/unpair`
- `WS /ws` com o mesmo Bearer no handshake: a TV envia status JSON.
- `quality`: `low_latency` (default) ou `lossless`.

**Atenção:** o contrato acima foi tirado do código do celular (`AudioBridgeClient.kt`,
`NsdDiscoveryManager.kt`). Não escrevi uma especificação separada. Se mudar um lado, mude o outro.

## O que já foi feito

- Repositório: `github.com/subsoloundergroundx-sudo/wifi-audio` (público), branch `main`.
- Clone local: `C:\Users\Administrator\Documents\GitHub\wifi-audio`.
- App do celular gerado no AI Studio (raiz do repo, Kotlin + Compose + Media Session).
- `tv-app/` criado: Gradle, `AndroidManifest.xml`, `MainActivity.kt` (tela com PIN, status, botão
  Unpair), `BridgeServer.kt` (NanoHTTPD + WebSocket, porta 8765), `BridgePlayer.kt` (ExoPlayer).
- Gradle wrapper copiado para `tv-app/` (`gradlew`, `gradle/wrapper/*`).
- Workflows:
  - `.github/workflows/build-tv.yml`: dispara em `tv-app/**`.
  - `.github/workflows/build-phone.yml`: dispara em `app/**` e arquivos Gradle da raiz.
  - Os dois gravam `build.log` e enviam como artifact (`tv-build-log`, `phone-build-log`) mesmo
    quando falham, e enviam o APK em caso de sucesso (`wifi-audio-tv-debug`, `wifi-audio-phone-debug`).

## Estado atual (honesto)

- **Os dois builds falharam no passo `Build debug APK`.** Ainda não temos o log. Causa exata desconhecida.
- Suspeitas (não confirmadas):
  1. O app do celular usa `com.google.gms.google-services` e `secrets-gradle-plugin`. Ambos
     costumam exigir arquivos que não estão no repo (`google-services.json`, `local.properties`
     ou chaves do Maps). Ver `gradle/libs.versions.toml` e `app/build.gradle.kts`.
  2. Versões no `libs.versions.toml` do celular (AGP `9.1.1`, Kotlin `2.4.21`, Compose BOM `2026.06.01`)
     podem não existir no Maven. Ver `build.log` quando estiver disponível.
  3. O TV usa AGP `8.7.3`, Kotlin `2.0.21`, `nanohttpd-websocket:2.3.1`, `media3 1.5.1`.
     Podem existir erros de API (ex.: `NanoWSD.WebSocket.onOpen` / `openWebSocket`) que só o compilador acusa.
- `tv-app/` NÃO foi testado em aparelho. Não sabemos se o PIN, o pareamento e a reprodução funcionam.
- O celular NÃO foi instalado ainda.
- O radar na TV hoje mostra só celulares **conectados**, não celulares **procurando**.
  Para mostrar os que procuram, o app do celular também precisaria se anunciar.

## Regras de trabalho com este usuário

- Build sempre no Actions. Não compilar localmente.
- Usar Desktop Commander para ler/escrever arquivos e rodar git na máquina dele (`C:\Users\Administrator\...`).
- Commits: `git -c user.name=subsoloundergroundx-sudo commit ...` e `git push origin main`.
  A credencial do push fica no Git Credential Manager da máquina. Nunca pedir, colar ou escrever tokens.
- Verificar status dos builds pela API pública (`api.github.com/repos/subsoloundergroundx-sudo/wifi-audio/actions/runs`),
  sem credencial. Os logs completos exigem login. Por isso os workflows agora salvam `build.log` como artifact,
  e o usuário precisa baixá-lo e enviar.
- ADB está em `C:\Users\Administrator\platform-tools\adb.exe`.
- Nunca colocar senhas, tokens ou chaves no repositório (ele é público).
- Não ler `github-recovery-codes.txt` (na Área de Trabalho). É sensível.

## Próximos passos (em ordem)

1. Pedir ao usuário para baixar o artifact `tv-build-log` (e `phone-build-log`) em
   Actions → run mais recente → Artifacts, e colar o erro aqui ou subir o arquivo.
2. Corrigir a causa dos dois builds. Se o celular depender de `google-services.json` ou de chaves,
   remover esses plugins do build (o app de celular não precisa de Firebase para o MVP).
3. Quando o APK da TV compilar: baixar `wifi-audio-tv-debug`, instalar na TV Philips via ADB
   (`adb connect <IP_TV>:5555`, `adb install -r app-debug.apk`), anotar o PIN da tela e o IP da TV.
4. Quando o APK do celular compilar: baixar `wifi-audio-phone-debug`, instalar no Xiaomi via ADB
   (depuração USB ou sem fio). Anotar o IP do celular.
5. Testar: pareamento por PIN, play de uma URL de áudio, pause, volume.
6. Depois: o celular se anunciar para o radar da TV; detecção de apps de música ativos (Media Session).
