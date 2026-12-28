# Cluster 17 • Piloto para o Clio Sedan 2002

[Baixar o APK de teste](https://raw.githubusercontent.com/microtexa/cluster-universal/main/piloto17/Cluster-Piloto-17.apk)

Instala em paralelo com a versão 16. O botão Atualizar do piloto abre esta página. A distribuição da v16 continua inalterada. Esta edição concentra-se no painel e no diagnóstico de leitura. Os menus de personalização, som, viagem, SPP e apagamento da v16 não fazem parte da interface piloto.

## Teste no carro parado

1. Feche o Ediag e desconecte a v16. No Android 11, ative Bluetooth e localização e permita a localização para a busca BLE. Use o Kingbolen já configurado na v16.
2. Abra Cluster 17 e toque em Conectar BLE. Aguarde a busca automática e as tentativas Renault. O botão Desconectar interrompe a sessão.
3. Observe os três indicadores. Bluetooth mostra o transporte. Kingbolen mostra uma resposta do adaptador. ECU inclui respostas negativas e quadros brutos. O contador inclui leituras e quadros Renault recebidos.
4. Arraste o carro para girar. Sensores mostra uma foto das leituras ao abrir. O traço longo indica que o valor não chegou ou expirou. Tensão OBD vem de ATRV. Tensão ECU vem de 0142. O consumo em L/h depende de 015E e o cálculo em km/L exige velocidade e vazão positivas.
5. Se faltarem dados, abra Log completo, use Recarregar e Copiar. O registro inclui as últimas 600 consultas, os últimos quadros 21xx por identificador na sessão e o histórico de transporte disponível. Revise antes de compartilhar em privado, pois pode haver identificadores. Evite postar o log em uma issue pública.

O fluxo tenta OBD automático antes da sessão KWP da v16. Respostas 7F 01 11 não fornecem sensores. Dados Renault 61xx ficam no registro até confirmar os identificadores, posições e escalas específicos da central. Faróis, setas, portas, cinto e outros sinais da carroceria não foram mapeados. Sem ensaio físico no carro. O painel original do veículo é a referência.

## Desenvolvimento

Esta extensão reutiliza o classes.dex e os assets do APK v16 da raiz (SHA-256 1bf271db648e94ecbbcff5a0e47cac89e0528bad6b1e6d9d7420295adcd8118a). O arquivo stub/MainActivity.java é apenas a interface de compilação. O APK final inclui a classe original. Para recompilar nesta pasta com Java 21, disponibilize em sdk/ o android.jar API 35, aapt2, ecj.jar 3.37, r8.jar com D8 e sign.jar com apksig. Use um PKCS12 próprio em private/pilot.p12 com alias pilot e senha em private/pass. Execute bash build.sh. Outra assinatura exige remover o piloto anterior ou mudar o identificador do pacote. Nunca publique a pasta private.

O teste Check.java usa quadros sintéticos, com zero real, expiração, negativo, respostas truncadas e dados proprietários. A verificação do APK cobre assinaturas v1, v2 e v3.
