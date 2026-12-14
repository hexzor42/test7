# FCM Push — подключение (опционально, сервер работает и без него)

Чтобы включить реальные push-уведомления когда приложение в фоне:

1. Создайте проект в https://console.firebase.google.com
2. Добавьте Android-приложение с package `com.messenger.app`, скачайте `google-services.json` → положите в `messenger/android/app/google-services.json`
3. В том же проекте: Project Settings → Service accounts → Generate new private key → скачайте JSON → сохраните как `messenger/server/firebase-service-account.json`
4. Пересоберите Android: в `android/app/build.gradle.kts` уже подключён `firebase-messaging`, раскомментируйте `apply plugin: "com.google.gms.google-services"` если Android Studio попросит (уже добавлен).
5. Перезапустите сервер: `npm install` (подтянет `firebase-admin`) → `npm run dev` → в логах появится `FCM enabled`

Без этих файлов сервер просто пишет `[push:mock]` в консоль и всё остальное работает (socket в foreground).
