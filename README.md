# Olitt Fotos

App Android da **Olitt** que transforma um **celular antigo** num "HD da família": ele fica em casa, no carregador e no Wi-Fi, e guarda automaticamente as fotos tiradas nos outros celulares. Sem nuvem, sem mensalidade e sem precisar de root.

## Como funciona (para o usuário)

1. Instale o app nos dois celulares.
2. No **celular antigo**, escolha **"Este celular vai GUARDAR as fotos"**. Aparece um **PIN** de 6 dígitos.
3. No **celular do dia a dia**, escolha **"Este é o meu celular"**. O app acha o celular antigo sozinho na rede; é só digitar o PIN.
4. Escolha o que guardar: **todas as fotos**, **alguns álbuns** ou **só as que você selecionar**. O app marca com ✔ as que já estão guardadas. O que estiver no automático vai pelo Wi-Fi, mais ou menos a cada hora.

No celular antigo, as fotos ficam na galeria, na pasta **Imagens/OlittFotos/<celular que enviou>/<álbum>**, e continuam lá mesmo se o app for desinstalado.

## Como funciona (técnico)

| Parte | O que faz |
|---|---|
| `server/ServerService` | Serviço em primeiro plano (foreground service `specialUse`) que mantém o servidor ligado, segura Wi-Fi e CPU acordados e anuncia o servidor na rede via mDNS (`_olittfotos._tcp`). Liga sozinho no boot. |
| `server/PhotoServer` | Servidor HTTP (NanoHTTPD) na porta **8765**. Rotas: `GET /ping`, `GET /auth`, `GET /list`, `GET /has`, `PUT /upload`. Tudo, menos `/ping`, exige o cabeçalho `X-Olitt-Pin`. |
| `server/PhotoStore` | Grava as fotos recebidas no MediaStore (galeria) e evita duplicadas (mesmo álbum + nome + tamanho). |
| `client/Discovery` | Acha o servidor na rede via NSD, sem digitar IP. Se o IP do servidor mudar, o backup procura de novo sozinho. |
| `client/UploadWorker` + `client/SentStore` | WorkManager envia as fotos escolhidas e as dos álbuns automáticos. Um banco local lembra foto por foto o que já foi, e o app confere com o servidor. Foto apagada no servidor não é reenviada sozinha. |
| `server/Gallery` + `ui/GalleryScreen`, `ui/TrashScreen` | Abas Fotos e Lixeira do celular-servidor: grade por data, tela cheia, editar, compartilhar, restaurar e apagar. A lixeira é a do próprio Android (11+). |
| `update/` | Confere os Releases a cada 6 horas. Com root, instala sozinho; sem root, avisa e pede um toque. |
| `ui/` | Telas em Jetpack Compose, em português e pensadas para quem não entende de tecnologia. |

- Kotlin + Jetpack Compose, `minSdk 29` (Android 10+), `targetSdk 35`.
- Só funciona dentro da mesma rede Wi-Fi (por enquanto, sem acesso de fora de casa).
- Por enquanto só fotos (vídeos ficam para a próxima versão).

## Baixar o APK de teste

Todo push na `main` gera um APK automaticamente (GitHub Actions). Ele aparece em **Releases** como "Olitt Fotos — teste N". Baixe o `.apk` direto no celular e instale.

Se o build falhar, o Actions abre uma **issue** com o erro.

## Compilar no PC

Abra a pasta no **Android Studio** (ele cuida do Gradle) e clique em **Run**. Pela linha de comando, com Gradle 8.11+ e JDK 17:

```bash
gradle assembleDebug
```

## Próximos passos

- Vídeos
- Acesso de fora de casa
- Vários celulares enviando para o mesmo servidor com nomes amigáveis
