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
  - It works in SDR only, and it pauses in HDR, 3D, game mode and when you turn the projector's own DBLE on while it works.
  - The texts say what to expect: the darkest step still gives about a third of the light. The percentages under 2.2 are places on the
    scale of the projector and not shares of the light. It shows best with Deep black at brightness 8 to 10.
  - In a pause it captures no picture, and at its start it leaves DBLE alone until there is something to dim.
  - The reason of a pause is named also when the video before it was protected.
  - Do not run it together with XgimiDynamicEngine or another program that drives the laser: both would send it their own level.

## What the Store says about 2.6

| language | text |
|---|---|
| en | Until now Dynamic laser never dimmed the light on these projectors: a fault in Lumen Core kept it paused. This version asks for the repaired Core. It works in SDR only, and the effect is modest: the darkest step is about a third of the light. When it does nothing, the line under its row says why. Do not run it together with XgimiDynamicEngine or another program that drives the laser. |
| ar | حتى الآن لم يخفض الليزر الديناميكي الضوء على أجهزة العرض هذه أبدًا، لأن خللًا في Lumen Core أبقاه متوقفًا. يطلب هذا الإصدار Core بعد إصلاحه. يعمل في SDR فقط وتأثيره معتدل، فأدنى درجة هي نحو ثلث الضوء. عندما لا يفعل شيئًا يذكر السطر أسفله السبب. لا تشغّله مع XgimiDynamicEngine أو أي برنامج آخر يتحكم في الليزر. |
| be | Дагэтуль Дынамічны лазер ні разу не прыглушаў святло на гэтых праектарах: праз памылку ў Lumen Core ён увесь час стаяў на паўзе. Гэтай версіі патрэбны выпраўлены Core. Працуе толькі ў SDR, эфект умераны: на самай цёмнай ступені каля трэці святла. Калі ён нічога не робіць, радок пад ім кажа чаму. Не запускайце разам з XgimiDynamicEngine або іншай праграмай, якая кіруе лазерам. |
| de | Bisher hat der dynamische Laser das Licht dieser Projektoren nie gedimmt: Ein Fehler in Lumen Core hielt ihn in der Pause. Diese Version verlangt den reparierten Core. Er arbeitet nur in SDR und wirkt begrenzt: Die dunkelste Stufe ist etwa ein Drittel des Lichts. Tut er nichts, sagt die Zeile darunter warum. Nicht zusammen mit XgimiDynamicEngine oder einem anderen Programm für den Laser verwenden. |
| es | Hasta ahora el láser dinámico nunca atenuó la luz en estos proyectores: un fallo de Lumen Core lo mantenía en pausa. Esta versión pide el Core reparado. Funciona solo en SDR y el efecto es moderado: el nivel más oscuro es cerca de un tercio de la luz. Cuando no hace nada, la línea de debajo dice por qué. No lo use junto con XgimiDynamicEngine ni con otro programa que controle el láser. |
| fr | Jusqu'ici, le laser dynamique n'a jamais baissé la lumière sur ces projecteurs : une erreur de Lumen Core le gardait en pause. Cette version exige le Core réparé. Il ne marche qu'en SDR et l'effet est modéré : au plus sombre reste environ un tiers de la lumière. S'il ne fait rien, la ligne en dessous dit pourquoi. Ne l'utilisez pas avec XgimiDynamicEngine ou un autre programme pour le laser. |
| it | Finora il laser dinamico non ha mai abbassato la luce di questi proiettori: un errore di Lumen Core lo teneva in pausa. Questa versione richiede il Core corretto. Funziona solo in SDR e l'effetto è moderato: il livello più scuro è circa un terzo della luce. Quando non fa nulla, la riga sotto dice perché. Non usarlo insieme a XgimiDynamicEngine o a un altro programma che controlla il laser. |
| ja | これまでダイナミックレーザーは、これらのプロジェクターで光を弱めたことがありませんでした。Lumen Coreの不具合で常に一時停止していたためです。このバージョンには修正済みのCoreが必要です。SDRでのみ動作し、最も暗い段階でも光は約3分の1残るため、効果は控えめです。動作していないときは、下の行に理由が表示されます。XgimiDynamicEngineなど、レーザーを制御するほかのプログラムと同時に使わないでください。 |
| kk | Осы уақытқа дейін Динамикалық лазер бұл проекторларда жарықты ешқашан азайтқан жоқ: Lumen Core қатесі оны кідірісте ұстап тұрды. Бұл нұсқаға түзетілген Core керек. Тек SDR кезінде жұмыс істейді, әсері шамалы: ең күңгірт деңгей жарықтың үштен біріне жуық. Ештеңе істемегенде, астындағы жол себебін айтады. XgimiDynamicEngine немесе лазерді басқаратын басқа бағдарламамен бірге қоспаңыз. |
| ko | 지금까지 다이내믹 레이저는 이 프로젝터들에서 빛을 줄인 적이 없습니다. Lumen Core의 오류로 계속 일시 중지되어 있었습니다. 이 버전에는 수정된 Core가 필요합니다. SDR에서만 작동하며, 가장 어두운 단계에서도 빛의 약 3분의 1이 남아 효과는 크지 않습니다. 작동하지 않을 때는 아래 줄에 이유가 표시됩니다. XgimiDynamicEngine이나 레이저를 제어하는 다른 프로그램과 함께 사용하지 마세요. |
| pl | Dotąd dynamiczny laser nigdy nie przyciemnił światła w tych projektorach: przez błąd w Lumen Core cały czas był wstrzymany. Ta wersja wymaga naprawionego Core. Działa tylko w SDR, a efekt jest umiarkowany: najciemniejszy stopień to około jednej trzeciej światła. Gdy nic nie robi, wiersz pod nim mówi dlaczego. Nie używaj razem z XgimiDynamicEngine ani z innym programem, który steruje laserem. |
| pt | Até agora o laser dinâmico nunca reduziu a luz nestes projetores: um erro do Lumen Core mantinha-o em pausa. Esta versão pede o Core corrigido. Só funciona em SDR e o efeito é moderado: o nível mais escuro é cerca de um terço da luz. Quando não faz nada, a linha por baixo diz porquê. Não o use juntamente com o XgimiDynamicEngine ou outro programa que controle o laser. |
| pt-BR | Até agora o laser dinâmico nunca reduziu a luz nestes projetores: um erro do Lumen Core o mantinha em pausa. Esta versão pede o Core corrigido. Só funciona em SDR e o efeito é moderado: o nível mais escuro é cerca de um terço da luz. Quando não faz nada, a linha abaixo diz o motivo. Não use junto com o XgimiDynamicEngine ou outro programa que controle o laser. |
| ru | До сих пор Динамический лазер ни разу не приглушал свет на этих проекторах: из-за ошибки в Lumen Core он всегда стоял на паузе. Этой версии нужен исправленный Core. Работает только в SDR, эффект умеренный: на самой тёмной ступени около трети света. Когда он ничего не делает, строка под ним говорит почему. Не запускайте вместе с XgimiDynamicEngine или другой программой, которая управляет лазером. |
| tr | Dinamik lazer bu projektörlerde şimdiye kadar ışığı hiç kısmadı: Lumen Core'daki bir hata onu hep duraklatılmış tutuyordu. Bu sürüm onarılmış Core'u ister. Yalnızca SDR'de çalışır ve etkisi sınırlıdır: en karanlık basamak ışığın yaklaşık üçte biridir. Bir şey yapmadığında altındaki satır nedenini söyler. XgimiDynamicEngine veya lazeri yöneten başka bir programla birlikte kullanmayın. |
| uk | Досі Динамічний лазер жодного разу не приглушував світло на цих проєкторах: через помилку в Lumen Core він увесь час стояв на паузі. Цій версії потрібен виправлений Core. Працює лише в SDR, ефект помірний: на найтемнішому рівні близько третини світла. Коли він нічого не робить, рядок під ним каже чому. Не запускайте разом з XgimiDynamicEngine чи іншою програмою, яка керує лазером. |
| zh-CN | 此前动态激光在这些投影仪上从未调暗过光源：Lumen Core 的一个错误让它一直处于暂停状态。此版本需要修复后的 Core。它只在 SDR 下工作，效果有限：最暗一档仍有约三分之一的光。不工作时，下面的一行会说明原因。请勿与 XgimiDynamicEngine 或其他控制激光的程序同时使用。 |
| zh-TW | 此前動態雷射在這些投影機上從未調暗過光源：Lumen Core 的一個錯誤讓它一直處於暫停狀態。此版本需要修復後的 Core。它只在 SDR 下運作，效果有限：最暗一級仍有約三分之一的光。不運作時，下面的一行會說明原因。請勿與 XgimiDynamicEngine 或其他控制雷射的程式同時使用。 |
