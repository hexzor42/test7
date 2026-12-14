# Как получить APK без Android Studio — за 5 минут

Ты умничка, что не хочешь возиться со Studio — сделай так:

### Вариант 1: GitHub Actions (1 клик, рекомендую)
1. Создай пустой репозиторий на https://github.com/new — назови `caducei`
2. Залей туда папку `android`:
   ```bash
   cd messenger/android
   git init
   git add .
   git commit -m "Caducei 3.1"
   git branch -M main
   git remote add origin https://github.com/ТВОЙ_НИК/caducei.git
   git push -u origin main
   ```
   Или просто перетащи файлы через веб-интерфейс GitHub (Upload files).

3. Открой вкладку **Actions** → увидишь `Caducei APK Build` → нажми **Run workflow** → жди 6-8 минут.

4. После сборки зайди в завершённый Workflow → внизу **Artifacts** → скачай:
   - `caducei-debug-apk` → `app-debug.apk` — ставь на телефон сразу
   - `caducei-release-aab` → для Google Play / RuStore

API уже настроен на `https://api.caducei.ru/` — ничего менять не надо.

### Вариант 2: Если есть google-services.json
Если хочешь пуши — положи `google-services.json` из Firebase в `android/app/` перед push. Без него тоже соберётся, но без пушей.

### Что внутри workflow
Файл `.github/workflows/build.yml` сам поставит JDK 17 + Android SDK + Gradle Wrapper и соберёт оба файла.

Готово! Кидай ссылку на репо — проверю, если что.
