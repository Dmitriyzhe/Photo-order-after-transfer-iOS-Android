# Photo Order after Transfer

**Moved your photos from iPhone to Android and now everything is shuffled in "Recent" and in
the Instagram gallery? Here's the fix.**

**Перенесли фото з iPhone на Android, і тепер в «Останніх» та в галереї Instagram усе
перемішано? Ось рішення.**

### ⬇️ [Download APK / Завантажити APK](https://github.com/Dmitriyzhe/Photo-order-after-transfer-iOS-Android/releases/latest)

**[English](#english) · [Українська](#українська)**

---

## Українська

Після переносу фото з айфона на Samsung почалося. Дати під кожним фото правильні,
а от в альбомі «Останні» і коли вибираєш фото в Instagram, все вперемішку: вчорашнє фото
поруч із фото 2022 року, скриншот за тиждень десь у середині. Якщо часто викладаєш щось в
Instagram, без нормального порядку це просто мука.

Я пробував усе: виправляв дати в метаданих, перекидав фото через комп'ютер, Google Фото. Нічого не допомагало. Два дні пішло на те, щоб зрозуміти, в чому
справа, і зробити те, що реально працює. Ось воно.

**В чому насправді проблема.** «Останні» в Галереї та вибір фото в Instagram сортують не
за датою зйомки, а за датою, коли файл *з'явився на телефоні*. При переносі файли
копіюються в довільному порядку, тож і ця дата довільна. А змінити її напряму Android не
дає.

**Що робить застосунок.** По черзі, від найстарішого фото до найновішого, акуратно
«перезакидає» кожен файл на тому ж місці. Телефон думає, що фото додали в правильному
порядку, і «Останні» та Instagram нарешті показують усе так, як знімали. Самі фото не
змінюються: ні якість, ні ім'я, ні дата зйомки.

Нижче детально, як це працює, наскільки це безпечно і як користуватися.

> ⚠️ Чесно: я зробив це для одного телефона (Samsung Galaxy Z Flip, Android 17), і там
> воно спрацювало. На інших телефонах не перевіряв. Тому спершу натисніть «Перевірка» і
> «Тест: 20 найновіших» і подивіться результат, перш ніж запускати на все.

<sub>Ключові слова: фото перемішались після переносу з iPhone на Android, неправильний
порядок фото Samsung Галерея «Останні», Instagram галерея не по даті, Smart Switch фото не
по порядку, date added, фото не по порядку після переносу, фото перемешались после переноса
с айфона на андроид, порядок фото Instagram Android.</sub>

---

## English

Short version: after moving photos from an iPhone to a Samsung, every photo shows the
right date, but "Recent" in the Gallery and the Instagram photo picker were a total mess.
Fixing metadata, re-copying from a PC, Google Photos: nothing helped. It
took me two days to figure out what's really going on and build something that works. Here
it is.

> ⚠️ Honest note: built for and tested on one phone (Samsung Galaxy Z Flip, Android 17).
> Other phones are untested, so run **Check** and **Test: 20 newest** first.

<sub>Keywords: photos out of order after iPhone to Android transfer, Samsung Gallery Recent
wrong order, Instagram gallery photos not in order Android, Smart Switch photos wrong order,
Google Photos wrong order after transfer, MediaStore date added, fix photo order Android.</sub>

### The problem

After moving photos from an iPhone (or any other phone) to Android, the gallery shows the
correct shooting date on every photo, yet **"Recent" in the gallery and the photo picker in
Instagram (and other apps) are completely shuffled.**

The reason: those screens are not sorted by *date taken* but by **"date added"** — the moment
each file appeared on this phone. A transfer copies files in arbitrary order, so "date added"
is random. Android does not let you edit that value directly.

### What this app does

It re-adds every photo and video **one by one, from oldest to newest by shooting date**, one
second apart. Each file gets a new "date added", and since the files are processed in shooting
order, "date added" ends up in exactly the same order as "date taken". The newest photo ends
up on top of "Recent" and of the Instagram picker.

Per file:

1. copy the file next to itself under a hidden name (`.reorder_tmp_…`);
2. compare the copy with the original **byte for byte** — on any mismatch the copy is deleted
   and the original is left untouched;
3. only then delete the original and rename the copy to the original name;
4. ask the media scanner to re-read the file, wait 1 second, go on.

Content, quality, file name, shooting date and file date stay the same.

### Safety

- Only photos and videos (jpg, jpeg, heic, heif, png, webp, gif, dng, mp4, mov, 3gp, m4v)
  in the phone's internal shared storage. Everything under `Android/` (app data) is skipped.
- The original is removed only when an identical copy already exists.
- If the phone dies mid-file, the next start finds the hidden copy and puts it back.
- Stops by itself when free space drops below file size + 1 GB.
- Resumable: the position is saved after every file.
- Everything is logged to `Documents/PhotoOrder/reorder.log`.
- No network access, no analytics. The app has no internet permission.

### How to use

1. Install the APK (see Releases, or build it yourself, see below).
2. Open **Photo Order** ("Порядок фото") and grant **All files access** (button 1) and
   **unrestricted battery** (button 2).
3. Press **Check**. It builds the list from the phone's media database and changes nothing.
   The list is saved to `Documents/PhotoOrder/reorder.list` if you want to look at it.
4. Press **Test: 20 newest**. It re-adds only the 20 newest files. Open your gallery's
   "Recent" or the Instagram picker and check that they are now in the right order.
5. Press **Run all**. Keep the phone on the charger and **don't take or save photos while it
   runs**: a new file would get a "date added" in the middle of the run. It takes about 1–2 s
   per file, so 10 000 files take roughly 4–6 hours. You can close the app: it keeps working
   in the background and shows progress in a notification.
6. If something interrupts it (reboot, battery), press **Run all** again: it continues where
   it stopped.

Files without any shooting date are processed first, so they go to the bottom of "Recent"
instead of the top.

### Notes

- Made for a Samsung Galaxy Z Flip (One UI, Android 17) after an iPhone → Android transfer.
  Other phones and Android versions have not been tested yet.
- In our test the media database kept each file's id, so favourites and albums should stay,
  but check this on your phone with the 20-file test first.
- If cloud backup (Google Photos, OneDrive…) is on, re-added files are the same files, so they
  are not uploaded twice, but the backup app may re-check them.

### Build

No Gradle needed. Requirements: JDK 17+ and the Android SDK with build-tools and an
android-34+ platform.

```bash
export ANDROID_HOME=/path/to/Android/Sdk
export JAVA_HOME=/path/to/jdk     # optional if java is on PATH
./build.sh                         # -> out/PhotoOrder.apk
```

The first build generates a signing key `release.jks` (ignored by git). Keep it: updates of
an installed app must be signed with the same key.

### License

MIT, see [LICENSE](LICENSE).

---

## Українська: як працює і як користуватися

### Проблема

Після переносу фото з iPhone (чи з іншого телефона) на Android, в Галереї кожне фото показує
правильну дату зйомки, але **«Останні» в Галереї та вибір фото в Instagram повністю
перемішані.**

Причина: ці екрани сортують не за датою зйомки, а за **датою додавання**, тобто за тим, коли
файл з'явився на цьому телефоні. Під час переносу файли копіюються в довільному порядку, тож
ця дата випадкова. Змінити її напряму Android не дає.

### Що робить застосунок

Він по черзі «перезакидає» кожне фото й відео **від найстарішого до найновішого за датою
зйомки**, по одному на секунду. Кожен файл отримує нову дату додавання, і порядок цих дат
точно збігається з порядком зйомки. Найновіше фото опиняється нагорі «Останніх» і в
Instagram.

З кожним файлом:

1. робить копію поруч з прихованим іменем (`.reorder_tmp_…`);
2. звіряє копію з оригіналом **байт у байт**. Якщо щось не збіглося, копія видаляється,
   оригінал не чіпається;
3. лише тоді видаляє оригінал і перейменовує копію в ім'я оригіналу;
4. просить телефон перечитати файл, чекає 1 секунду, переходить до наступного.

Вміст, якість, ім'я файлу, дата зйомки й дата файлу лишаються ті самі.

### Безпека

- Тільки фото й відео у внутрішній пам'яті телефону. Теку `Android/` (дані застосунків) не
  чіпає.
- Оригінал видаляється тільки тоді, коли вже є ідентична копія.
- Якщо телефон вимкнувся посеред файлу, при наступному запуску прихована копія повертається
  на місце.
- Сам зупиняється, якщо вільного місця менше, ніж розмір файлу + 1 ГБ.
- Можна продовжити з того самого місця: позиція зберігається після кожного файлу.
- Усі дії записуються в `Documents/PhotoOrder/reorder.log`.
- Без інтернету й аналітики: застосунок не має дозволу на мережу.

### Як користуватись

1. Встанови APK (з Releases або збери сам, див. нижче).
2. Відкрий **«Порядок фото»**, дай **«Доступ до всіх файлів»** (кнопка 1) і
   **«Без обмежень батареї»** (кнопка 2).
3. Натисни **«Перевірка»**. Застосунок складе список із бази фото телефону й нічого не
   змінить. Список зберігається в `Documents/PhotoOrder/reorder.list`.
4. Натисни **«Тест: 20 найновіших»**. Буде оброблено тільки 20 найновіших файлів. Відкрий
   «Останні» в Галереї або вибір фото в Instagram і перевір, що вони стоять правильно.
5. Натисни **«Запустити все»**. Тримай телефон на зарядці й **нічого не знімай і не зберігай,
   поки працює**, інакше новий файл отримає дату додавання посередині. Це 1–2 с на файл,
   тобто 10 000 файлів займуть приблизно 4–6 годин. Застосунок можна закрити, він працює у
   фоні й показує прогрес у повідомленні.
6. Якщо щось перервало роботу (перезавантаження, батарея), знову натисни **«Запустити все»**,
   і він продовжить з того самого місця.

Файли взагалі без дати зйомки обробляються першими, тому опиняються внизу «Останніх», а не
нагорі.

### Збірка

Gradle не потрібен. Потрібні JDK 17+ і Android SDK з build-tools та платформою android-34+.
Див. команди в англійській частині вище.

### Ліцензія

MIT, див. [LICENSE](LICENSE).
