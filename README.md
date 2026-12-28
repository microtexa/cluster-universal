# Cluster Universal 17

[Baixar a versão 17](https://raw.githubusercontent.com/microtexa/cluster-universal/main/Cluster-Universal.apk) · [Como testar no carro](LEIA-ME.txt)

O painel tenta OBD automático antes da sessão KWP da v16. Respostas 7F 01 11 indicam recusa do serviço. Os quadros Renault 61xx ficam no registro até confirmar identificadores, posições e escalas da central. O registro traz as últimas 600 consultas, os últimos quadros por identificador da sessão e o histórico de transporte disponível. Não envie registros com identificadores em issues públicas.

## Compilação da extensão

A extensão em v17 reutiliza classes.dex e assets do APK 16. O arquivo stub/MainActivity.java serve apenas para compilar a interface com as classes originais. A pasta não contém o código-fonte original da v16.

Na pasta v17, obtenha a base com `git show 35e0eaaddbf561b567c69ee78bd61e6e2fbb93c6:Cluster-Universal.apk > base.apk`. O script verifica o SHA-256 antes de usar o arquivo. Com Java 21, coloque em sdk/ o android.jar API 35, aapt2, ecj.jar 3.37, r8.jar com D8 e sign.jar com apksig. O script usa um PKCS12 local em private/cluster-universal.keystore e lê alias, senha da loja e senha da chave nos arquivos locais private/alias, private/store e private/key. Mantenha a pasta private fora do Git. Execute bash build.sh em ambiente local de confiança. Para atualizar uma instalação existente a assinatura precisa corresponder.

O teste Check.java usa respostas sintéticas para verificar conversões, zero real, expiração, respostas negativas, truncadas e proprietárias. A verificação de assinatura cobre v1, v2 e v3. Ainda não foi possível testar em aparelho físico.
