set -e
echo "1bf271db648e94ecbbcff5a0e47cac89e0528bad6b1e6d9d7420295adcd8118a  base.apk" | sha256sum -c -
if [ ! -f assets/drive.webp ]; then unzip -oq ../Cluster-Universal.apk assets/drive.webp; fi
unzip -oq base.apk classes.dex "assets/*"
rm -rf out
mkdir -p out/dex
java -jar sdk/ecj.jar -8 -proc:none -cp sdk/android.jar -d out stub/MainActivity.java pilot/*.java
mkdir -p out/stub/br/microtexa/cluster; mv out/br/microtexa/cluster/MainActivity.class out/stub/br/microtexa/cluster/
java -cp sdk/r8.jar com.android.tools.r8.D8 --classpath out/stub --min-api 23 --lib sdk/android.jar --output out/dex out/br/microtexa/cluster/*.class
sdk/aapt2 link --manifest pilot/AndroidManifest.xml -I sdk/android.jar -A assets -o out/base.apk
cp out/dex/classes.dex out/classes2.dex
zip -qj out/base.apk classes.dex out/classes2.dex
java -jar sdk/ecj.jar -8 -proc:none -cp out:sdk/sign.jar -d out tests/*.java SignPilot.java
java -ea -cp out br.microtexa.cluster.Check
java -ea -cp out br.microtexa.cluster.LogTest
java -ea -cp out br.microtexa.cluster.ChannelTest
java -ea -cp out br.microtexa.cluster.DriveTest
java -ea -cp out br.microtexa.cluster.LiveTest
java -ea -cp out br.microtexa.cluster.LocalTest
CLUSTER_PASS=$(cat private/store) CLUSTER_ALIAS=$(cat private/alias) CLUSTER_KEY_PASS=$(cat private/key) java -cp out:sdk/sign.jar SignPilot
