# Verli Phone Diagnostic — Android

Aplicativo Android livre (GPL-3.0) da **Verli Concerto de Celulares** para
diagnóstico do aparelho do cliente, com consentimento explícito na tela.
Somente leitura: não altera nada no celular, não monitora em segredo e não
é antivírus.

## O que ele faz

- Mostra diagnóstico real do aparelho: marca, modelo, versão do Android,
  bateria e carregamento, temperatura da bateria, RAM, armazenamento, tela,
  rede (Wi-Fi/dados/sem rede) e tempo ligado. O que não dá para ler aparece
  como "não disponível" — nada é inventado.
- Lista os apps de terceiros com permissões sensíveis concedidas (câmera,
  microfone, localização, SMS, contatos, armazenamento etc.), com contagem.
  Para isso declara a permissão `QUERY_ALL_PACKAGES`: sem ela o Android não
  deixa enxergar todos os apps instalados e a lista ficaria incompleta. A
  lista é somente leitura e só aparece quando o usuário toca no botão.
- Envia o diagnóstico para o painel da assistência somente quando o cliente
  informa o código de vinculação fornecido pela assistência e marca o
  consentimento na tela:
  `POST https://verli-phone-diagnostic.joaopauloverli25.workers.dev/api/device/report`
  Sem código e sem consentimento, nada é enviado. O diagnóstico na tela e a
  lista de apps funcionam sem código.

## Privacidade

- Sem monitoramento secreto, sem rastreadores, sem Google Play Services e
  sem bibliotecas proprietárias: usa apenas o SDK do Android (Java puro,
  sem AndroidX).
- Não é antivírus e não promete proteção absoluta.
- Sem bypass de FRP/iCloud, sem desbloqueio de aparelho e sem descobrir
  senhas.
- O código de vinculação fica salvo no aparelho (SharedPreferences) para a
  próxima vez; o consentimento precisa ser marcado a cada envio.

## Como compilar

Requisitos: JDK 17, Android SDK (platform 34) e Gradle 8.x.

```sh
gradle assembleDebug
```

O APK sai em `app/build/outputs/apk/debug/app-debug.apk`.
`applicationId: br.com.verli.phonediagnostic`, `versionCode 1`,
`versionName 1.0`, `minSdk 26`, `targetSdk 34`.

## Como instalar e usar

1. Instale o APK (pelo F-Droid, quando publicado, ou manualmente permitindo
   a instalação de apps da fonte usada).
2. No painel da assistência, a Verli gera o código em **Conectar celular**.
3. No aplicativo, cole o código, marque o consentimento e toque em
   **Enviar para a assistência**.

## Licença

GPL-3.0-only — texto completo em [LICENSE](LICENSE).
Copyright (C) 2026 João Paulo Verli / Verli Concerto de Celulares.
