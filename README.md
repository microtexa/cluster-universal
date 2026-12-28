# Cluster Universal 20

[Baixar a versão 20](https://raw.githubusercontent.com/microtexa/cluster-universal/main/Cluster-Universal.apk) · [Como testar no carro](LEIA-ME.txt)

O painel tenta KWP rápido e lento no endereço 7A e depois OBD automático. O transporte aguarda o terminador > e bloqueia novos envios se a resposta estiver incompleta. Respostas 7F 01 11 indicam recusa do serviço. Os quadros Renault 61xx ficam no registro até confirmar identificadores, posições e escalas da central. O TXT contém o histórico da execução atual. A prévia mostra as últimas 600 consultas. Não envie registros com identificadores em issues públicas.

## Compilação da extensão

A extensão em v20 reutiliza classes.dex e assets do APK 16. O arquivo stub/MainActivity.java serve apenas para compilar a interface com as classes originais. A pasta não contém o código-fonte original da v16.

Na pasta v20, obtenha a base com `git show 35e0eaaddbf561b567c69ee78bd61e6e2fbb93c6:Cluster-Universal.apk > base.apk`. O script verifica o SHA-256 antes de usar o arquivo. Com Java 21, coloque em sdk/ o android.jar API 35, aapt2, ecj.jar 3.37, r8.jar com D8 e sign.jar com apksig. O script usa um PKCS12 local em private/cluster-universal.keystore e lê alias, senha da loja e senha da chave nos arquivos locais private/alias, private/store e private/key. Mantenha a pasta private fora do Git. Execute bash build.sh em ambiente local de confiança. Para atualizar uma instalação existente a assinatura precisa corresponder.

O teste Check.java usa respostas sintéticas para verificar conversões, zero real, expiração, respostas negativas, truncadas e proprietárias. A verificação de assinatura cobre v1, v2 e v3. Ainda não foi possível testar em aparelho físico.

ChannelTest cobre fragmentação, atraso, respostas incompatíveis, bloqueio até o fim da resposta atrasada, reconexão e validação de origem KWP. O endereço 7A é uma hipótese a verificar no veículo. A leitura dos comandos da UCH depende da identificação do módulo de carroceria e da correspondência entre os estados de diagnóstico e os dados do veículo.

## Modelos do Clio

Os cinco painéis reutilizam as imagens do Clio da versão 16. A arte de abertura do Microtexa Drive 25 pode ser extraída de assets/drive.webp do APK da versão 20. Para recompilar, coloque esse arquivo em v20/assets/drive.webp antes do build. O script gera Cluster-Universal-20.apk. O arquivo de distribuição da raiz mantém o nome usado pelo atualizador.

DriveTest reproduz trechos da v19 e usa amostras sintéticas para verificar os dois mostradores. A leitura real de cada sensor depende da central. Os comandos de iluminação da UCH ainda não têm mapeamento validado.
