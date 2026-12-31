# Dynamic laser for Lumen OS (Store module)

- 2.0: runs as a Lumen Store module on Lumen Core: the laser follows the picture under Core's
  limits, the projector's own DBLE is off while it runs.
- 2.1: the projector's own DBLE is off only while Dynamic laser really works. When it pauses (HDR,
  3D, game mode, Full frame to black, or you turn DBLE on yourself) DBLE comes back at once and works as usual; it goes
  off again when Dynamic laser resumes. Before, simply having the module installed could keep DBLE off. While it runs,
  ClipGuard leaves DBLE alone instead of fighting over it.
- 2.2: a visible effect. The scene's average brightness now leads and small bright lights
  count less, so a dark scene really gets darker blacks (a night scene with a few lights: about half the light on
  Balanced, before about 70 %, close to what the stock DBLE already does); bright scenes keep the full light. Presets:
  Subtle 45 %, Balanced 20 %, Aggressive 8 %, Deep black 0 (the projector's lowest calibrated step). With Lumen OS
  images after an earlier change it also keeps working after a signal or picture mode change (the projector turned its
  own DBLE back on and Dynamic laser stopped until DBLE was turned off by hand).
- 2.3: the row stands beside the projector's own DBLE rows in the professional settings again
  (with a Lumen OS whose Lumen Core reads module places; an older one keeps it at the end of the Picture page). A
  remote button given Dynamic laser shows the small bar like the other professional settings.
- 2.4: the same rule. Until then many projectors showed nothing of it, for two reasons outside of this module: Lumen Core
  sent the laser level together with colour levels of zero, so the light stayed at its lowest step whatever the scene was,
  and the projector's own DBLE, which comes back by itself after a change of signal, stopped Dynamic laser for good. Lumen
  Core repaired both in the betas from 2026-12-19 on and in every Lumen Core from the Store.
- 2.5: the row says why, when Dynamic laser does nothing: HDR, 3D and game mode keep the normal light, the projector's own
  dynamic black is on, the picture cannot be measured (protected video), another add-on holds the light, the projector
  refuses to change it, your brightness is at its lowest step. Picture HUD shows the same in short (DL PAUSE HDR). And the
  light no longer jumps to full for a moment in a dark scene: two changes that reached Lumen Core too close together made
  it give the whole light back.
- 2.6: the first version that can dim on these projectors. Everything before it stood still there, for a fault outside of this module: Lumen Core took
  the vendor's word for a 2D picture for 3D and kept the module paused, in SDR too, and what 2.4 says about the repair was not the whole of it. The way
  back to your brightness asked for the lowest light, so it had to be repaired first. Lumen Core has both since level 18, and this version asks for it.
  - It works in SDR only. It pauses in HDR, 3D and game mode, with Boost, with the iris at Dynamic, F5, F5.5 or F7, and when you turn the projector's own DBLE on while
    it works. With Boost and at those stops of the iris the projector drives the light itself. At F5.5 and F7 it does dim while Allow lowering brightness at F5.5 and F7 holds
    a brightness of yours.
  - The line under its row names the reason that Lumen Core gives, and says what to change: Boost and the iris too. Until now it guessed, and named DBLE for whatever was
    not HDR, 3D or game mode. Picture HUD shows the same in short (DL PAUSE IRIS).
  - The texts say what to expect: the darkest step still gives about a third of the light. The percentages under 2.2 are places on the
    scale of the projector and not shares of the light. It shows best with Deep black at brightness 8 to 10.
  - In a pause it captures no picture, and at its start it leaves DBLE alone until there is something to dim.
  - The reason of a pause is named also when the video before it was protected.
  - Do not run it together with XgimiDynamicEngine or another program that drives the laser: both would send it their own level.

## What the Store says about 2.6

| language | text |
|---|---|
| en | Until now Dynamic laser never dimmed the light here: a fault in Lumen Core kept it paused. This version asks for the repaired Core. It works in SDR only and pauses in 3D, in game mode, with Boost and with the iris at Dynamic, F5, F5.5 or F7. The line under its row says why. The effect is modest: the darkest step is about a third of the light. Do not run it together with XgimiDynamicEngine. |
| ar | حتى الآن لم يخفض الليزر الديناميكي الضوء على أجهزة العرض هذه أبدًا، لأن خللًا في Lumen Core أبقاه متوقفًا. يطلب هذا الإصدار Core بعد إصلاحه. يعمل في SDR فقط، ويتوقف مؤقتًا في 3D ووضع الألعاب ومع Boost وعندما يكون IRIS ديناميكيًا أو على F5 أو F5.5 أو F7، ويذكر السطر أسفله السبب. تأثيره معتدل، فأدنى درجة هي نحو ثلث الضوء. لا تشغّله مع XgimiDynamicEngine. |
| be | Дагэтуль Дынамічны лазер тут ні разу не прыглушаў святло: праз памылку ў Lumen Core ён увесь час стаяў на паўзе. Гэтай версіі патрэбны выпраўлены Core. Працуе толькі ў SDR, а ў 3D, гульнявым рэжыме, з Boost, пры дынамічным IRIS і на F5, F5.5 і F7 становіцца на паўзу: радок пад ім кажа чаму. Эфект умераны: на самай цёмнай ступені каля трэці святла. Не запускайце разам з XgimiDynamicEngine. |
| de | Bisher hat der dynamische Laser hier nie gedimmt: Ein Fehler in Lumen Core hielt ihn an. Diese Version verlangt den reparierten Core. Er arbeitet nur in SDR und pausiert bei 3D, im Spielemodus, mit Boost, bei dynamischer Blende, F5, F5.5 und F7. Die Zeile darunter sagt warum. Die Wirkung ist begrenzt: Die dunkelste Stufe ist etwa ein Drittel des Lichts. Nicht zusammen mit XgimiDynamicEngine. |
| es | Hasta ahora el láser dinámico nunca atenuó la luz aquí: un fallo de Lumen Core lo mantenía en pausa. Esta versión pide el Core reparado. Funciona solo en SDR y se pausa con 3D, en el modo de juego, con Boost, con la apertura dinámica y en F5, F5.5 y F7; la línea de debajo dice por qué. El efecto es moderado: el nivel más oscuro es cerca de un tercio de la luz. No lo use con XgimiDynamicEngine. |
| fr | Jusqu'à présent, le laser dynamique n'a jamais baissé la lumière ici : une erreur de Lumen Core le gardait en pause. Il faut le Core réparé. Il ne marche qu'en SDR. Pause en 3D, en mode jeu, avec Boost, l'ouverture dynamique et à F5, F5.5 et F7 ; la ligne en dessous dit pourquoi. L'effet est modéré : au plus sombre reste environ un tiers de la lumière. Ne l'utilisez pas avec XgimiDynamicEngine. |
| it | Finora qui il laser dinamico non ha mai abbassato la luce: un errore di Lumen Core lo teneva in pausa. Questa versione richiede il Core corretto. Funziona solo in SDR e va in pausa con il 3D, in modalità gioco, con Boost, con l'apertura dinamica e a F5, F5.5 e F7; la riga sotto dice perché. L'effetto è moderato: il livello più scuro è circa un terzo della luce. Non usarlo con XgimiDynamicEngine. |
| ja | これまでダイナミックレーザーは、これらのプロジェクターで光を弱めたことがありませんでした。Lumen Coreの不具合で常に一時停止していたためです。このバージョンには修正済みのCoreが必要です。SDRでのみ動作し、3D、ゲームモード、Boostのとき、また絞りがダイナミック、F5、F5.5、F7のときは一時停止します。理由は下の行に表示されます。最も暗い段階でも光は約3分の1残るため、効果は控えめです。XgimiDynamicEngineなど、レーザーを制御するほかのプログラムと同時に使わないでください。 |
| kk | Осы уақытқа дейін Динамикалық лазер мұнда жарықты ешқашан азайтқан жоқ: Lumen Core қатесі оны кідірісте ұстады. Бұл нұсқаға түзетілген Core керек. Тек SDR-де жұмыс істейді, ал 3D, ойын режимінде, Boost қосулы кезде, IRIS динамикалық болғанда және F5, F5.5, F7 мәндерінде кідіреді: астындағы жол себебін айтады. Ең күңгірт деңгей жарықтың үштен біріне жуық. XgimiDynamicEngine-мен бірге қоспаңыз. |
| ko | 지금까지 다이내믹 레이저는 이 프로젝터들에서 빛을 줄인 적이 없습니다. Lumen Core의 오류로 계속 일시 중지되어 있었습니다. 이 버전에는 수정된 Core가 필요합니다. SDR에서만 작동하며, 3D, 게임 모드, Boost에서, 그리고 조리개가 다이내믹, F5, F5.5, F7일 때는 일시 중지됩니다. 이유는 아래 줄에 표시됩니다. 가장 어두운 단계에서도 빛의 약 3분의 1이 남아 효과는 크지 않습니다. XgimiDynamicEngine이나 레이저를 제어하는 다른 프로그램과 함께 사용하지 마세요. |
| pl | Dotąd dynamiczny laser nigdy tu nie przyciemnił światła: przez błąd w Lumen Core był wstrzymany. Ta wersja wymaga naprawionego Core. Działa tylko w SDR, a pauza jest przy 3D, w trybie gry, z Boost, przy dynamicznej przysłonie, F5, F5.5 i F7; wiersz pod nim mówi dlaczego. Efekt jest umiarkowany: najciemniejszy stopień to około jednej trzeciej światła. Nie używaj razem z XgimiDynamicEngine. |
| pt | Até agora o laser dinâmico nunca reduziu a luz aqui: um erro do Lumen Core mantinha-o em pausa. Esta versão pede o Core corrigido. Só funciona em SDR e fica em pausa com 3D, no modo de jogo, com Boost, com a abertura dinâmica e em F5, F5.5 e F7; a linha por baixo diz porquê. O efeito é moderado: o nível mais escuro é cerca de um terço da luz. Não o use juntamente com o XgimiDynamicEngine. |
| pt-BR | Até agora o laser dinâmico nunca reduziu a luz aqui: um erro do Lumen Core o mantinha em pausa. Esta versão pede o Core corrigido. Só funciona em SDR e fica em pausa com 3D, no modo de jogo, com Boost, com a abertura dinâmica e em F5, F5.5 e F7; a linha abaixo diz o motivo. O efeito é moderado: o nível mais escuro é cerca de um terço da luz. Não use junto com o XgimiDynamicEngine. |
| ru | До сих пор Динамический лазер здесь ни разу не приглушал свет: из-за ошибки в Lumen Core он стоял на паузе. Этой версии нужен исправленный Core. Работает только в SDR, а в 3D, игровом режиме, с Boost, при динамической диафрагме и на F5, F5.5 и F7 встаёт на паузу: строка под ним говорит почему. Эффект умеренный: на самой тёмной ступени около трети света. Не запускайте вместе с XgimiDynamicEngine. |
| tr | Dinamik lazer bu projektörlerde şimdiye kadar ışığı hiç kısmadı: Lumen Core'daki bir hata onu hep duraklatılmış tutuyordu. Bu sürüm onarılmış Core'u ister. Yalnızca SDR'de çalışır; 3D'de, oyun modunda, Boost açıkken, IRIS dinamikken ve F5, F5.5 ve F7'de duraklar, altındaki satır nedenini söyler. En karanlık basamak ışığın yaklaşık üçte biridir. XgimiDynamicEngine ile birlikte kullanmayın. |
| uk | Досі Динамічний лазер тут жодного разу не приглушував світло: через помилку в Lumen Core він увесь час стояв на паузі. Цій версії потрібен виправлений Core. Працює лише в SDR, а в 3D, ігровому режимі, з Boost, за динамічного IRIS і на F5, F5.5 та F7 стає на паузу: рядок під ним каже чому. Ефект помірний: на найтемнішому рівні близько третини світла. Не запускайте разом з XgimiDynamicEngine. |
| zh-CN | 此前动态激光在这些投影仪上从未调暗过光源：Lumen Core 的一个错误让它一直处于暂停状态。此版本需要修复后的 Core。它只在 SDR 下工作，在 3D 和游戏模式下、开启 Boost 时，以及光圈为动态、F5、F5.5 或 F7 时会暂停，下面的一行会说明原因。效果有限：最暗一档仍有约三分之一的光。请勿与 XgimiDynamicEngine 或其他控制激光的程序同时使用。 |
| zh-TW | 此前動態雷射在這些投影機上從未調暗過光源：Lumen Core 的一個錯誤讓它一直處於暫停狀態。此版本需要修復後的 Core。它只在 SDR 下運作，在 3D 和遊戲模式下、開啟 Boost 時，以及光圈為動態、F5、F5.5 或 F7 時會暫停，下面的一行會說明原因。效果有限：最暗一級仍有約三分之一的光。請勿與 XgimiDynamicEngine 或其他控制雷射的程式同時使用。 |
