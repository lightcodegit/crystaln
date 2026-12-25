<div align="center">

<img src="desktop/src/main/resources/crystaln/icon.png" width="128" alt="CrystalN">

# CrystalN

**Мультипротокольный VPN-клиент для Android, Linux и Windows**

Один процесс ядра, живая статистика трафика, умный выбор сервера,
защита от рекламы — без аналитики и телеметрии.

[Протоколы](#поддерживаемые-протоколы) · [Установка](#установка) · [Сборка](#сборка) · [Архитектура](#архитектура)

</div>

---

## Поддерживаемые протоколы

| Протокол | Ядро | Транспорты / фичи |
|---|---|---|
| VMess | Xray | tcp, ws, gRPC, httpupgrade, xhttp, kcp, quic, h2 |
| VLESS | Xray | те же + flow (xtls-rprx-vision) |
| Trojan | Xray | TLS, все транспорты |
| Shadowsocks | Xray | все методы ядра |
| SOCKS5 / HTTP / HTTPS | Xray | с авторизацией и без |
| WireGuard | amneziawg-go | wg-quick конфиг, AllowedIPs, DNS |
| AmneziaWG | amneziawg-go | junk-параметры Jc/Jmin/Jmax/S1/S2/H1–H4 |
| OpenVPN | openvpn 2.6 | .ovpn конфиг, UDP/TCP, инлайн-сертификаты, auth-user-pass |
| Hysteria2 | hysteria (официальный) | QUIC, SNI, obfs salamander, insecure, up/down mbps, `hysteria2://` ссылки |
| TUIC | sing-box | QUIC/UDP, контроль перегрузки, ссылки `tuic://` |
| AnyTLS | sing-box | TLS-туннель поверх TCP |
| Hysteria (v1) | sing-box | QUIC, ссылки `hysteria://` |

TLS и REALITY настраиваются для любого Xray-профиля (SNI, uTLS fingerprint,
ALPN, publicKey/shortId/spiderX).

## Возможности

- 🪄 **Первый запуск без борьбы** — короткий мастер настройки: приветствие →
  загрузка ядер (Linux) и импорт первого профиля → подключение.
- 🌐 **Два режима** — локальный прокси (SOCKS+HTTP, без root) и полный TUN
  через tun2socks.
- 🚀 **Автовыбор быстрейшего сервера** — перед автоподключением пингуются все
  серверы и берётся самый живой.
- 🛡️ **Anti-leak** — DNS через туннель и блокировка рекламы
  (`geosite:category-ads-all → block`).
- 📊 **Статистика** — трафик и время по каждому профилю, счётчики в карточке.
- 🩺 **Диагностика** — DNS, доступность сервера (проба под каждый протокол)
  и offline-проверка конфига.
- 🔐 **Экспорт-«сейф»** — AES-256-GCM бэкап профилей, подписок и настроек с
  паролем; при импорте пароль запрашивается автоматически.
- 🔄 **Обновления** — приложение сверяется с GitHub Releases и предлагает
  открыть страницу релиза, когда вышла новая версия.
- 🕵️ **Обезличивание имён серверов** — вместо названий профилей показывается
  флаг страны и номер («🇩🇪 #4»); ссылка и таймаут для проверки подключения
  настраиваются в разделе «Подключение».
- 🧩 **Split tunneling**: приложения мимо VPN или только выбранные приложения
  через VPN. Работает на всех семействах протоколов: Xray, sing-box,
  Hysteria2, OpenVPN, WireGuard/AmneziaWG.
- 🛑 **Kill-switch**: при обрыве туннеля трафик блокируется вместо ухода
  напрямую.
- 🔐 **Блокировка приложения**: вход по отпечатку пальца или PIN устройства.
- 🎨 **Оформление**: темы и палитры, классическое стекло или Liquid с настоящим
  преломлением фона, фон-жидкость и гироскоп-параллакс, AMOLED-режим.
- 🗂️ **Профили**: группы, избранное и поиск; проверка доступности всех
  профилей с пробой под каждый протокол.

## Установка

### Android

Скачайте APK из [Releases](https://github.com/lightcodegit/crystaln/releases/latest):
`crystaln-1.2.0-debug.apk` (universal, работает на любом телефоне) или
облегчённый вариант под вашу архитектуру: `crystaln-1.2.0-arm64-v8a-debug.apk`
(большинство телефонов), `crystaln-1.2.0-armeabi-v7a-debug.apk` (старые
32-битные устройства), `crystaln-1.2.0-x86_64-debug.apk` (эмуляторы).
Для каждой архитектуры есть также подписанный release-APK. Или соберите сами
(см. [Сборка](#сборка)) и установите. Понадобится Android 7+.

### Linux

Три способа — выбирайте свой:

**AppImage — универсально, без установки** (любой дистрибутив):

```bash
chmod +x crystaln-1.2.0-x86_64.AppImage
./crystaln-1.2.0-x86_64.AppImage
```

> Нужен только `libfuse2` (или запуск с `APPIMAGE_EXTRACT_AND_RUN=1`).

**Gear Lever** (GNOME, Flathub) — откройте AppImage кнопкой «Открыть»: он сам
перенесёт приложение в свою папку, создаст ярлык в меню и будет следить за
обновлениями. Метаданные интеграции уже встроены в AppImage.

**Скрипт-setup** — работает на любом дистрибутиве, без root:

```bash
tools/setup.sh install                    # в ~/.local (без root)
tools/setup.sh install app.AppImage --system  # системно (sudo)
tools/setup.sh uninstall                  # удалить; профили сохраняются
```

**Windows** — установщик `.msi`:

```bat
gradlew.bat :desktop:packageMsi
```

Ставится в Program Files, ярлык в меню «Пуск». На Windows доступны все
режимы, как на Linux:

- **Прокси** — SOCKS `127.0.0.1:10808` / HTTP `127.0.0.1:10809` через xray.
- **TUN** — tun2socks + wintun: весь трафик системы через VPN. Права
  администратора запрашиваются один раз за сессию (один UAC-запрос).
- **WireGuard / AmneziaWG / OpenVPN** — туннель поднимается как
  Windows-сервис (`amneziawg.exe /installtunnelservice`), OpenVPN запускается
  с драйвером wintun. Все бинарники (включая wintun.dll, amneziawg.exe и
  openvpn.exe) скачиваются кнопкой «Обновить бинарники» и работают
  портативно — сторонний софт устанавливать не нужно.

Только на Windows: иконка в системном трее со статусом подключения
(серая точка — VPN выключен, зелёная — подключено; закрытие окна
сворачивает приложение, VPN продолжает работать; правый клик — меню
с подключением, отключением, статусом и выходом), уведомления Windows
при подключении / отключении VPN и автозагрузка при входе в систему
(«Настройки → Подключение → Запускать при входе в систему», запись
в HKCU Run).

**rpm / deb** — классические пакеты (в комплекте свой JRE):

```bash
sudo dnf install ./crystaln-1.2.0-1.x86_64.rpm   # Fedora
```

### Root на Linux — один раз, навсегда

TUN-режиму нужны права root. При первом подключении приложение ставит
**systemd-сервис-хелпер** (как в AmneziaVPN): пароль запрашивается один раз,
затем все подключение/отключение/смена сети идут через сервис без диалогов.
Доступ к сервису ограничен uid'ом установщика (SO_PEERCRED).

<details>
<summary>Как вручную удалить root-хелпер</summary>

```bash
sudo systemctl disable --now crystaln-helper.socket
sudo rm /etc/systemd/system/crystaln-helper.{socket,@.service} \
        /usr/lib/crystaln/crystaln-helper.py /etc/crystaln-helper.uid
sudo systemctl daemon-reload
```

</details>

## Сборка

Требования: JDK 17 для Android-версии (CI использует JDK 17), toolchain
JDK 21 для desktop-модуля, Android SDK с платформой 37.2 (compileSdk 37).
Desktop-модуль собирается на **Linux, Windows и macOS**.

```bash
# 1. Скачать ядра: Xray-биндинги + Hysteria2 (WireGuard придёт сам из Maven Central)
bash tools/fetch_cores.sh          # Windows: bash tools/fetch_cores.sh
bash tools/fetch_hysteria.sh       # ядро Hysteria2 для Android

# 2. Android: debug-APK
./gradlew assembleDebug            # → app/build/outputs/apk/debug/

# Linux (desktop): запуск окна
./gradlew :desktop:run

# Linux: пакеты
./gradlew :desktop:packageAppImage                    # AppImage (любой Linux)
./gradlew :desktop:packageRpm                         # rpm (нужен rpmbuild)
./gradlew :desktop:packageDistributionForCurrentOS    # deb+rpm (deb нужен dpkg-deb)

# Windows: установщик msi (gradlew.bat на Windows)
./gradlew :desktop:packageMsi

# Тесты
./gradlew :app:testDebugUnitTest :desktop:test
```

<details>
<summary>Ядра: сборка AmneziaWG и OpenVPN для Android</summary>

```bash
bash tools/build_awg_core.sh          # нужны Go 1.25+ и Android NDK → AAR
bash tools/build_openvpn_core.sh      # нужен NDK; OpenSSL/LZO/LZ4 линкуются статически
```

</details>

## Импорт серверов

- Кнопка «импорт»: буфер обмена, файл, QR-код или ссылка.
  Парсит построчно `vless://`, `trojan://`, `ss://` (SIP002 и legacy),
  `vmess://` (v2rayN), `socks5://`, `hysteria2://` / `hy2://`, `http(s)://`.
- **WireGuard/AWG** — вставьте готовый wg-quick конфиг
  (`PrivateKey/Address/DNS` + `[Peer]`).
- **OpenVPN** — вставьте `.ovpn` текст (сертификаты должны быть inline:
  `<ca>`, `<cert>`, `<key>`).
- **Подписки** — HTTPS-URL в настройках; фоновое обновление раз в 6 часов,
  слияние без дублей, удаление подписки не трогает ручные профили.
- Повторный импорт тех же ссылок обновляет существующие профили.

## Особенности платформ

### Linux

- Протоколы: Xray-семейство через официальный xray-core; WireGuard через
  системный `wg-quick` или userspace `amneziawg-go`; AmneziaWG — userspace
  (`amneziawg-go` + `awg setconf`, модуль ядра не нужен); OpenVPN через
  системный `openvpn`.
- Бинарники (`xray`, `tun2socks`, `amneziawg-go`, `awg`, `geosite.dat`)
  скачиваются в `~/.local/share/crystaln/bin` кнопкой «Обновить бинарники».
- Данные: конфиги в `~/.config/crystaln`, журнал в
  `~/.local/share/crystaln/logs`. Дочерние процессы останавливаются при
  закрытии окна.
- Кнопка «назад» окна и привычная навигация как на Android; при первом
  запуске — мастер настройки.

### Android

- Плитка Quick Settings и домашний виджет: тумблер одним тапом.
- Адаптивная иконка (API 26+) с monochrome-слоем для Android 13+.
- Мягкий перезапуск туннелей Xray после смены сети (Wi-Fi ↔ мобильная);
  WireGuard/AWG переживают смену собственным watchdog'ом.
- Split tunneling на всех протоколах и kill-switch (раздел «Инструменты»).
- Блокировка приложения по биометрии, тёмная тема и AMOLED-режим.
- Кнопка назад ходит по истории экранов (редактор ← настройки ← главный).

## Архитектура

```
ui/            Compose UI: экраны, glass-поверхности (classic и Liquid Backdrop),
               фон-жидкость и гироскоп
data/          Профили (JSON), парсер share-ссылок, подписки, диагностика,
               зашифрованный экспорт (vault), настройки, проверка обновлений
service/       CrystalVpnService: VpnService для Xray-семейства, включая
               outbound в Hysteria2 и sing-box; VpnManager, split-tunnel plan
wg/            WireGuardTunnel: официальный GoBackend (свой VpnService)
openvpn/       OpenVPN core runner и менеджер соединения
xray/          Генератор конфига Xray + обёртка над libv2ray
hysteria/      Hysteria2 core runner и ping-проба
singbox/       sing-box core runner (TUIC/AnyTLS/Hysteria v1) и ping-проба
net/           TcpPing; на desktop также TunnelManager и root-хелпер
desktop/       Compose Desktop приложение для Linux и Windows
```

<details>
<summary>Как это работает внутри</summary>

- **Xray-семейство.** Сервис поднимает TUN (`establish()`), свой пакет
  исключён из VPN (`addDisallowedApplication`) — трафик ядра не зацикливается.
  fd передаётся в `CoreController.startLoop(config, fd)`; inbound —
  `{"protocol": "tun"}` со сниффингом http/tls/quic.
- **WireGuard.** Официальный `com.wireguard.android:tunnel` (wireguard-go):
  бэкенд сам стартует свой VpnService (`GoBackend$VpnService`), конфиг —
  из wg-quick текста.
- **OpenVPN.** Ядро `libovpnexec.so` — дочерний процесс (как в ics-openvpn);
  приложение слушает management-сокет, отвечает `IFCONFIG`/`ROUTE`/`DNSSERVER`,
  передаёт fd через SCM_RIGHTS (`needok 'OPENTUN' ok`). Статистика —
  `>BYTECOUNT`.
- **Hysteria2.** Официальный клиент hysteria запускается как дочерний процесс
  (Android: `libhysteria.so` из jniLibs; desktop: бинарник из «Обновить
  бинарники») с сгенерированным YAML-конфигом; ядро поднимает локальный SOCKS5
  на 127.0.0.1:17901, а xray (владелец TUN) направляет туда весь трафик
  через SOCKS-outbound — фичи Xray-семейства работают без изменений.
- **sing-box семейство.** Для TUIC, AnyTLS и Hysteria v1 запускается ядро
  sing-box (`libsingbox.so`, дочерний процесс) с mixed inbound на
  `127.0.0.1:17902`. Xray, как и в случае с Hysteria2, маршрутизирует трафик
  через SOCKS-outbound на этот локальный порт, поэтому все фичи Xray (DNS
  через туннель, ad blocking, split tunneling) работают без изменений.
- **Split tunneling.** Одна функция `splitTunnelPlan` выбирает ровно один
  список для `VpnService.Builder` (allowed XOR disallowed), потому что Builder
  запрещает смешивать списки. План применяется в `CrystalVpnService`, OpenVPN
  сервисе и в конфигах WireGuard/AmneziaWG (IncludedApplications и
  ExcludedApplications). На desktop для WireGuard и AmneziaWG те же правила
  задают AllowedIPs, для OpenVPN добавляются явные маршруты, для Xray и
  sing-box действуют маршрутные правила по доменам и IP.
- **Kill-switch.** На desktop Linux при подключении ставится цепочка nftables
  (разрешён только VPN интерфейс и loopback), на Windows блокировка включается
  при обнаруженном обрыве туннеля, на Android после неожиданной потери туннеля
  запускается blackhole интерфейс блокировщика.
- **Linux root-хелпер.** systemd socket-активация: `crystaln-helper.socket`
  слушает `/run/crystaln-helper.sock`, на каждое соединение стартует root-процесс
  `crystaln-helper@.service`; приложение шлёт base64-скрипты, получает код
  возврата и вывод. Проверка SO_PEERCRED против `/etc/crystaln-helper.uid`.

</details>

## Ограничения

- VPN/TUN-сценарии проверяются на реальных устройствах: unit-тесты покрывают
  конфиги, парсеры и хранилища, но не поднимают туннель.
- OpenVPN: только inline-сертификаты, `http-proxy` игнорируется, TAP не
  поддерживается на Android.

## Известные особенности сети

Если Gradle падает с `(bad_record_mac) Tag mismatch` при скачивании — это
нестабильный канал к repo.maven.apache.org; в `settings.gradle.kts` подключено
зеркало `maven-central.storage-download.googleapis.com`, а в `gradle.properties`
принудителен TLS 1.2. Повторная сборка подхватывает уже скачанное из кэша.

---

<div align="center">

CrystalN · v1.2.0 · без аналитики, без телеметрии

</div>

## Документация

Подробное руководство пользователя: [docs/CrystalN_User_Guide.ru.md](docs/CrystalN_User_Guide.ru.md) — быстрый старт, работа с профилями и группами, настройки (включая язык интерфейса, split tunneling и kill-switch), решение проблем и порядок сборки/релиза.

## Лицензия

Код проекта — [MIT](LICENSE). Сторонние ядра и библиотеки (Xray, tun2socks,
amneziawg, OpenVPN, Compose) распространяются под своими лицензиями —
см. [NOTICE.md](NOTICE.md).
