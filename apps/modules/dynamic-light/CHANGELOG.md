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

## What the Store says about 2.5

| language | text |
|---|---|
| en | When Dynamic laser does nothing, the line under its row now says why: HDR, 3D, game mode, the projector's own dynamic black, a protected video, or another add-on that holds the light. And the light no longer jumps to full for a moment in a dark scene. |
| ar | عندما لا يفعل الليزر الديناميكي شيئًا، يذكر السطر أسفله السبب الآن: HDR أو 3D أو وضع الألعاب أو الأسود الديناميكي الخاص بجهاز العرض أو فيديو محمي أو إضافة أخرى تتحكم في الضوء. ولم يعد الضوء يقفز إلى أقصاه للحظة في مشهد مظلم. |
| be | Калі Дынамічны лазер нічога не робіць, радок пад ім цяпер кажа чаму: HDR, 3D, гульнявы рэжым, уласны дынамічны чорны праектара, абароненае відэа або іншае дапаўненне, якое кіруе святлом. І святло больш не ўспыхвае на імгненне ў цёмнай сцэне. |
| de | Wenn der dynamische Laser nichts tut, sagt die Zeile darunter jetzt warum: HDR, 3D, Spielemodus, das eigene dynamische Schwarz des Projektors, ein geschütztes Video oder eine andere Erweiterung, die das Licht steuert. Und das Licht springt in dunklen Szenen nicht mehr kurz auf volle Helligkeit. |
| es | Cuando el láser dinámico no hace nada, la línea de debajo dice ahora por qué: HDR, 3D, modo de juego, el negro dinámico propio del proyector, un vídeo protegido u otro complemento que controla la luz. Y la luz ya no salta al máximo por un momento en una escena oscura. |
| fr | Quand le laser dynamique ne fait rien, la ligne en dessous dit maintenant pourquoi : HDR, 3D, mode jeu, le noir dynamique propre au projecteur, une vidéo protégée ou un autre module qui contrôle la lumière. Et la lumière ne remonte plus d'un coup dans une scène sombre. |
| it | Quando il laser dinamico non fa nulla, la riga sotto ora dice perché: HDR, 3D, modalità gioco, il nero dinamico del proiettore, un video protetto o un altro componente che controlla la luce. E la luce non salta più al massimo per un attimo in una scena scura. |
| ja | ダイナミックレーザーが動作していないとき、その下の行に理由が表示されます。HDR、3D、ゲームモード、プロジェクター本体のダイナミックブラック、保護された映像、または光源を制御している別のアドオンです。暗いシーンで一瞬明るくなることもなくなりました。 |
| kk | Динамикалық лазер ештеңе істемегенде, астындағы жол енді себебін айтады: HDR, 3D, ойын режимі, проектордың өз динамикалық қарасы, қорғалған бейне немесе жарықты басқаратын басқа қосымша. Күңгірт көріністе жарық бір сәтке толық жанып кетпейді. |
| ko | 다이내믹 레이저가 작동하지 않을 때 아래 줄에 이유가 표시됩니다: HDR, 3D, 게임 모드, 프로젝터 자체의 다이내믹 블랙, 보호된 영상 또는 광원을 제어하는 다른 추가 기능. 어두운 장면에서 빛이 순간적으로 최대로 밝아지지 않습니다. |
| pl | Gdy dynamiczny laser nic nie robi, wiersz pod nim mówi teraz dlaczego: HDR, 3D, tryb gry, własna dynamiczna czerń projektora, chronione wideo lub inny dodatek, który steruje światłem. A światło nie skacze już na chwilę do pełnej jasności w ciemnej scenie. |
| pt | Quando o laser dinâmico não faz nada, a linha por baixo diz agora porquê: HDR, 3D, modo de jogo, o preto dinâmico do próprio projetor, um vídeo protegido ou outro suplemento que controla a luz. E a luz já não salta para o máximo por um momento numa cena escura. |
| pt-BR | Quando o laser dinâmico não faz nada, a linha abaixo agora diz o motivo: HDR, 3D, modo de jogo, o preto dinâmico do próprio projetor, um vídeo protegido ou outro complemento que controla a luz. E a luz não salta mais para o máximo por um momento em uma cena escura. |
| ru | Когда Динамический лазер ничего не делает, строка под ним теперь говорит почему: HDR, 3D, игровой режим, собственный динамический чёрный проектора, защищённое видео или другое дополнение, которое управляет светом. И свет больше не вспыхивает на миг в тёмной сцене. |
| tr | Dinamik lazer bir şey yapmadığında altındaki satır artık nedenini söyler: HDR, 3D, oyun modu, projektörün kendi dinamik siyahı, korumalı video veya ışığı yöneten başka bir eklenti. Işık da karanlık sahnede bir anlığına tam parlaklığa sıçramaz. |
| uk | Коли Динамічний лазер нічого не робить, рядок під ним тепер каже чому: HDR, 3D, ігровий режим, власний динамічний чорний проєктора, захищене відео або інше доповнення, яке керує світлом. І світло більше не спалахує на мить у темній сцені. |
| zh-CN | 动态激光不工作时，它下面的一行现在会说明原因：HDR、3D、游戏模式、投影仪自带的动态黑色、受保护的视频，或正在控制光源的其他附加组件。暗场景中光源也不会再突然跳到最亮。 |
| zh-TW | 動態雷射不運作時，它下面的一行現在會說明原因：HDR、3D、遊戲模式、投影機本身的動態黑色、受保護的影片，或正在控制光源的其他附加元件。暗場景中光源也不會再突然跳到最亮。 |
