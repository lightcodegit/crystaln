<div align="center">
  <img src="desktop/src/main/resources/crystaln/icon.png" width="96" alt="CrystalN">
  <h2>CrystalN</h2>
</div>

VPN-клиент для Android, Linux и Windows без аналитики и телеметрии.

Импортируйте конфиг из файла, ссылки, буфера обмена или QR-кода — и нажмите «Подключить». Приложение поднимет туннель и пойдёт трафик. На десктопе есть системный трей со статусом, на Android — плитка быстрых настроек и виджет домашнего экрана.

## Поддерживаемые протоколы

| Протокол | Ядро | Особенности |
|---|---|---|
| VMess | Xray | tcp, ws, gRPC, httpupgrade, xhttp, kcp, quic, h2; flow (xtls-rprx-vision) |
| VLESS | Xray | те же транспорты + flow |
| Trojan | Xray | TLS, все транспорты |
| Shadowsocks | Xray | все методы ядра |
| SOCKS5 / HTTP / HTTPS | Xray | с авторизацией и без |
| WireGuard | amneziawg-go | wg-quick конфиг, AllowedIPs, DNS |
| AmneziaWG | amneziawg-go | junk-параметры Jc/Jmin/Jmax/S1/S2/H1–H4 |
| OpenVPN | openvpn 2.6 | .ovpn конфиг, UDP/TCP, инлайн-сертификаты, auth-user-pass |
| Hysteria2 | hysteria | QUIC, SNI, обфускация salamander, `hysteria2://` ссылки |
| TUIC | sing-box | QUIC/UDP, контроль перегрузки |
| AnyTLS | sing-box | TLS-туннель поверх TCP |
| Hysteria (v1) | sing-box | QUIC, `hysteria://` ссылки |

TLS и REALITY настраиваются для любого Xray-профиля (SNI, uTLS fingerprint, ALPN, publicKey/shortId/spiderX).

## Основные возможности

**Подключение**
- Автовыбор быстрейшего сервера — перед подключением пингуются все профили, выбирается самый живой
- Автоподключение при запуске приложения и после перезагрузки устройства (Android)
- Always-on VPN — VPN автоматически восстанавливается после перезагрузки и смены сети Wi-Fi ↔ мобильная (Android)

**Разделение трафика**
- Split tunneling: выберите приложения, которые идут мимо VPN, или только те, которые через него
- Работает на всех платформах и всех протоколах

**Безопасность и приватность**
- Kill-switch: при обрыве туннеля трафик блокируется вместо ухода напрямую
- Блокировка рекламы через DNS в туннеле (geosite)
- Блокировка приложения по отпечатку пальца или PIN устройства
- Обезличивание имён серверов — вместо названий показывается флаг страны и номер (🇩🇪 #4)

**Подписки**
- Добавьте ссылку на конфиги один раз, приложение будет обновлять список серверов раз в шесть часов
- Повторный импорт тех же ссылок обновит существующие профили, не создав дублей

**Оформление**
- Тёмная и светлая тема, классическое стекло или «жидкое» с преломлением фона
- Фон-жидкость, который реагирует на наклон телефона
- AMOLED-режим — чисто чёрный фон в тёмной теме

**Профили**
- Группы, избранное, поиск
- Проверка доступности всех профилей с пробой под каждый протокол
- Диагностика — DNS, доступность сервера, проверка конфига без запуска туннеля

## Установка

### Android

Скачайте APK из [Releases](https://github.com/lightcodegit/crystaln/releases/latest):
- `crystaln-debug.apk` — универсальный, работает на любом телефоне
- `crystaln-arm64-v8a-debug.apk` — большинство современных телефонов
- `crystaln-armeabi-v7a-debug.apk` — старые 32-битные устройства
- `crystaln-x86_64-debug.apk` — эмуляторы

Для каждой архитектуры есть подписанный release-APK. Нужен Android 7 или новее.

### Linux

- `crystaln-x86_64.AppImage` — универсально, без установки (`chmod +x` и запуск)
- `crystaln-*.deb` — Debian/Ubuntu
- `crystaln-*.rpm` — Fedora/openSUSE
- Скрипт `tools/setup.sh` — установка в `~/.local` или системно

### Windows

Установщик `.msi` (собирается `gradlew.bat :desktop:packageMsi`). Ставится в Program Files, появляется в меню «Пуск».

На Windows доступны все режимы, как на Linux:
- Прокси — SOCKS `127.0.0.1:10808` / HTTP `127.0.0.1:10809` через Xray
- TUN — tun2socks + wintun: весь трафик системы через VPN (права администратора запрашиваются один раз)
- WireGuard / AmneziaWG / OpenVPN — туннель поднимается как системная служба

Иконка в системном трее показывает статус подключения.

## Сборка

Требуется JDK 17 для Android-версии, toolchain JDK 21 для desktop-модуля, Android SDK с платформой 37.2.

```bash
# 1. Скачать ядра (Xray-биндинги + Hysteria2)
bash tools/fetch_cores.sh
bash tools/fetch_hysteria.sh

# 2. Android APK
./gradlew assembleDebug

# 3. Десктопное окно
./gradlew :desktop:run

# 4. Пакеты Linux
./gradlew :desktop:packageAppImage   # AppImage
./gradlew :desktop:packageRpm        # rpm
./gradlew :desktop:packageDeb        # deb

# 5. Windows MSI
./gradlew.bat :desktop:packageMsi

# Тесты
./gradlew :app:testDebugUnitTest :desktop:test
```

## Импорт серверов

Кнопка «Импорт» принимает буфер обмена, файл, QR-код или ссылку. Понимает `vless://`, `trojan://`, `ss://` (SIP002 и legacy), `vmess://` (v2rayN), `socks5://`, `hysteria2://` / `hy2://`, `http(s)://`.

WireGuard — вставьте готовый wg-quick конфиг (`PrivateKey/Address/DNS` + `[Peer]`). OpenVPN — вставьте `.ovpn` текст с инлайн-сертификатами (`<ca>`, `<cert>`, `<key>`).

## Особенности платформ

**Android**
- Плитка Quick Settings и домашний виджет — переключатель одним тапом
- Кнопка «назад» ходит по истории экранов (редактор ← настройки ← главный)
- Мягкий перезапуск туннелей Xray после смены сети (Wi-Fi ↔ мобильная)

**Linux**
- Туннелю нужны root-права — при первом подключении приложение поставит systemd-сервис-хелпер (пароль запрашивается один раз)
- Данные: конфиги в `~/.config/crystaln`, журнал в `~/.local/share/crystaln/logs`

**Windows**
- Все бинарники (wintun.dll, amneziawg.exe, openvpn.exe) скачиваются кнопкой «Обновить бинарники» и работают портативно
- Закрытие окна сворачивает приложение в трей, VPN продолжает работать

## Ограничения

- VPN/TUN-сценарии проверяются на реальных устройствах; автотесты покрывают конфиги, парсеры и хранилища, но не поднимают туннель
- OpenVPN на Android принимает только inline-сертификаты, `http-proxy` игнорируется, TAP не поддерживается

Если Gradle падает с `(bad_record_mac) Tag mismatch` при скачивании — повторите попытку, это нестабильный канал к repo.maven.apache.org.

---

CrystalN · без аналитики, без телеметрии

[Руководство пользователя](docs/CrystalN_User_Guide.ru.md) · [Лицензия MIT](LICENSE)
