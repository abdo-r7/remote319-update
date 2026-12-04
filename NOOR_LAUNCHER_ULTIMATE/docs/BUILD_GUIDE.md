# دليل البناء — Build Guide

## 1. المتطلبات

| الأداة | الإصدار |
|---|---|
| JDK | 17 أو أحدث (البناء مُختبر على JDK 21) |
| Android SDK | Platform **37.2** (compileSdk) وأدوات البناء التي يطلبها AGP. يثبّتها Android Studio تلقائيًا |
| Gradle | 9.9.3 عبر `gradlew` المرفق، فلا حاجة لتثبيته |
| Android Studio | إصدار حديث يدعم AGP 9.5 (اختياري، فالبناء يعمل من سطر الأوامر) |

ملاحظة: `targetSdk = 35` لأن الهاتف المستهدف يعمل بأندرويد 15. أما `compileSdk = 37.2` فتحتاجه
مكتبات AndroidX الحالية وقت البناء فقط، ولا يغيّر سلوك التطبيق.

أول بناء يحتاج إنترنت لتنزيل المكتبات من Google Maven وMaven Central.

## 2. الأوامر

نفّذها من مجلد `NOOR_LAUNCHER_ULTIMATE`. في Windows استخدم `gradlew.bat`.

```bash
# نسخة التطوير (تُثبَّت بجانب نسخة الإصدار: معرّفها com.noor.launcher.debug)
./gradlew :app:assembleDebug
# الناتج: app/build/outputs/apk/debug/app-debug.apk

# كل الاختبارات
./gradlew testDebugUnitTest :core:islamic:test :core:model:test

# لقطات الشاشة: تسجيل ثم مقارنة
./gradlew :app:recordRoborazziDebug     # يكتب app/src/test/screenshots/*.png
./gradlew :app:verifyRoborazziDebug     # يفشل إن تغيّرت أي شاشة

# نسخة الإصدار (مصغّرة بـ R8 ومحذوف منها الموارد غير المستخدمة)
./gradlew :app:assembleRelease
# بتوقيع:  app/build/outputs/apk/release/app-release.apk
# بلا توقيع: app/build/outputs/apk/release/app-release-unsigned.apk (لا يُثبَّت قبل توقيعه)
```

التثبيت عبر USB (مع تفعيل USB debugging في خيارات المطوّر):

```bash
adb install -r app/build/outputs/apk/release/app-release.apk
```

## 3. توقيع نسخة الإصدار

**قاعدة:** المفتاح وكلمات المرور لا تدخل الكود ولا git أبدًا. ملف `.gitignore` يستبعد
`keystore.properties` و`*.jks` و`*.keystore` ومجلد `signing/`.

### 3.1 إنشاء مفتاح (مرة واحدة)

```bash
mkdir -p signing
keytool -genkeypair -v \
  -keystore signing/noor-release.jks -storetype PKCS12 \
  -alias noor-release -keyalg RSA -keysize 4096 -validity 10000 \
  -dname "CN=NOOR Launcher"
```

احفظ نسخة من الملف وكلمة المرور في مكان آمن خارج الحاسوب (مدير كلمات مرور، ووسيط غير
متصل). **إن ضاع المفتاح فلن تستطيع تحديث نور المثبّت، بل يجب حذفه، فتضيع إعداداته وترتيبه.**

### 3.2 ربط المفتاح بالبناء

إما ملف `keystore.properties` في جذر المشروع (لا يُرفع إلى git):

```properties
storeFile=signing/noor-release.jks
storePassword=••••••••
keyAlias=noor-release
keyPassword=••••••••
```

أو متغيرات بيئة، وهي الأنسب لخوادم البناء:

```bash
export NOOR_KEYSTORE_FILE=signing/noor-release.jks
export NOOR_KEYSTORE_PASSWORD=••••••••
export NOOR_KEY_ALIAS=noor-release
export NOOR_KEY_PASSWORD=••••••••
```

مع مفتاح PKCS12 تكون كلمة مرور المفتاح هي نفسها كلمة مرور المخزن.

### 3.3 التحقق من التوقيع

```bash
$ANDROID_HOME/build-tools/37.0.0/apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk
```

## 4. ملاحظات

* نسختا التطوير والإصدار موقّعتان بمفتاحين مختلفين، ولهما معرّفان مختلفان، فتُثبَّتان معًا. لا
  يمكن تحديث نسخة بأخرى موقّعة بمفتاح مختلف.
* يزيد `versionCode` مع كل إصدار في `app/build.gradle.kts`.
* أدوات معاينة Compose (`ui-tooling`) مضمّنة في نسخة التطوير فقط، ونسخة التطوير غير مصغّرة،
  لذلك حجمها أكبر بكثير من نسخة الإصدار. للاستخدام اليومي ثبّت نسخة الإصدار.
* إن فشل البناء بسبب الذاكرة فارفع `org.gradle.jvmargs` في `gradle.properties`.
