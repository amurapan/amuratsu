import channel from '../../../../distribution/fdroid/channel.json'

export const project = 'https://github.com/amurapan/amuratsu'
export const releases = project + '/releases'
export const android = channel.tag.slice(1)
export const desktop = '0.1.8-alpha.2'

function asset(version: string, suffix: string) {
  return releases + '/download/v' + version + '/Amuratsu-' + version + '-' + suffix
}

export const downloads = {
  apk: asset(android, 'arm64-v8a-release.apk'),
  universal: asset(android, 'universal-release.apk'),
  msi: asset(desktop, 'windows-x64.msi'),
  zip: asset(desktop, 'windows-x64.zip'),
  deb: asset(desktop, 'linux-x64.deb'),
  fdroid: 'https://fdroid.link/#https://amurapan.github.io/amuratsu/fdroid/repo?fingerprint=E5E8E6F14660E99D1814D2FFE07BBB7B3612E951C2A2C05C9FE9DFF503E8D531',
}

export const copy = {
  en: {
    overview: 'Overview', features: 'Features', faq: 'FAQ', download: 'Download',
    open: 'Open menu', close: 'Close menu', language: 'Language',
    line1: 'Read manga and novels, watch anime,',
    line2: 'and keep it all in one library.',
    get: 'Get for Android', platforms: 'All platforms', scroll: 'Scroll to explore',
    next: 'Next illustration', prev: 'Previous illustration', gallery: 'Cover illustrations',
    soundOn: 'Sound on', soundOff: 'Sound off', pause: 'Pause motion', play: 'Resume motion',
    artwork: ['A traveller above a mountain village', 'A wanderer by a waterfall', 'A reader beneath a floating castle'],
    tour: 'Inside the app',
    screens: [
      ['Your library', 'Find manga, books and anime in a single search. Save titles to your own shelves and pick up where you left off.'],
      ['Manga reader', 'Turn pages from right to left or scroll through a webtoon. Keep chapters on your phone for the trip home.'],
      ['Novel reader', 'Open an EPUB or a light novel. Set the type size and spacing, then switch to sepia or a black background for late nights.'],
      ['Video player', 'Choose an available dub or subtitle track. Double-tap to skip ten seconds at a time and resume from your last scene.'],
    ],
    downloadTitle: 'Get Amuratsu',
    versions: 'All releases', portable: 'Portable ZIP', universal: 'Universal APK',
    most: 'ARM64 APK', win: 'MSI installer', linux: 'DEB package',
    help: 'Questions',
    answers: [
      ['Is Amuratsu free?', 'Yes. Amuratsu is open source under the Apache 2.0 license. You can use it without an account. Some external services require their own account or subscription.'],
      ['Which download should I choose?', 'The ARM64 APK works on most recent Android phones. Choose the universal APK for other Android devices. On Windows, use the MSI installer or extract the portable ZIP. The Linux package is for x64 Debian and Ubuntu systems.'],
      ['Where do I find stories?', 'Start with the built-in catalogs, add extensions for other sources, or import your own files. Availability varies by title, region and source.'],
      ['Can I read offline?', 'Yes. Import local files or download supported chapters before you go offline. Your reading position is saved on your device.'],
      ['How do I update the app?', 'On Android, open Settings → Check for updates and confirm the installation. You can also update through the Amuratsu F-Droid repository. Desktop builds are available from GitHub Releases.'],
    ],
    guides: 'Guides', files: 'Local files', sources: 'Sources', development: 'Development',
    support: 'Support', issues: 'Report an issue', top: 'Back to top', based: 'Based on',
  },
  ru: {
    overview: 'Обзор', features: 'Возможности', faq: 'Вопросы', download: 'Скачать',
    open: 'Открыть меню', close: 'Закрыть меню', language: 'Язык',
    line1: 'Читай мангу и книги, смотри аниме',
    line2: 'и храни всё в одной библиотеке.',
    get: 'Скачать для Android', platforms: 'Все платформы', scroll: 'Листай дальше',
    next: 'Следующая иллюстрация', prev: 'Предыдущая иллюстрация', gallery: 'Иллюстрации обложки',
    soundOn: 'Звук включён', soundOff: 'Звук выключен', pause: 'Остановить анимацию', play: 'Включить анимацию',
    artwork: ['Путешественница над горной деревней', 'Странник у водопада', 'Читательница под парящим замком'],
    tour: 'В приложении',
    screens: [
      ['Библиотека', 'Ищи мангу, книги и аниме одним запросом. Раскладывай тайтлы по полкам и продолжай с того места, где остановился.'],
      ['Манга', 'Листай страницы справа налево или читай вебтуны с вертикальной прокруткой. Скачивай главы в дорогу.'],
      ['Книги и ранобэ', 'Открой EPUB или ранобэ. Подбери размер шрифта и межстрочный интервал. Для вечернего чтения попробуй сепию или чёрный фон.'],
      ['Плеер', 'Выбирай озвучку и субтитры из доступных дорожек. Двойное касание перематывает на десять секунд, а плеер запоминает, где ты остановился.'],
    ],
    downloadTitle: 'Скачать Amuratsu',
    versions: 'Все релизы', portable: 'ZIP без установки', universal: 'Универсальный APK',
    most: 'APK для ARM64', win: 'Установщик MSI', linux: 'Пакет DEB',
    help: 'Вопросы',
    answers: [
      ['Amuratsu бесплатный?', 'Да. Исходный код открыт по лицензии Apache 2.0. Приложение работает без регистрации. Для некоторых внешних сервисов понадобится аккаунт или подписка.'],
      ['Какую сборку скачать?', 'Для большинства современных телефонов подойдёт APK для ARM64, для остальных устройств на Android есть универсальный APK. На Windows можно установить MSI или распаковать ZIP. Пакет DEB подходит для 64-разрядных Debian и Ubuntu.'],
      ['Где искать тайтлы?', 'Начни со встроенных каталогов, добавь расширения или открой свои файлы. Наличие глав и серий зависит от тайтла, региона и источника.'],
      ['Можно читать без интернета?', 'Да. Импортируй свои файлы или заранее скачай главы, если источник это поддерживает. Приложение сохранит позицию чтения на устройстве.'],
      ['Как обновиться?', 'На Android открой «Настройки → Проверить обновления» и подтверди установку. Также можно обновляться через репозиторий Amuratsu в F-Droid. Сборки для компьютера доступны в релизах на GitHub.'],
    ],
    guides: 'Инструкции', files: 'Свои файлы', sources: 'Источники', development: 'Разработка',
    support: 'Поддержать', issues: 'Сообщить об ошибке', top: 'Наверх', based: 'На основе',
  },
}

export type Language = keyof typeof copy
