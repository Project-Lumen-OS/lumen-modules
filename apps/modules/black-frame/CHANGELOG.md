# Turn off light on black frames for Lumen OS (Store module)

- 3.5: a tester wrote twice that the light goes off in very dark scenes with "Only true black". The numbers and their reasons stand in Choice.java.
  - Only true black, the default, takes a picture for black only when there is nothing in it: no pixel above code 3 of 255, and 56 pixels of
    the capture at most at 2 and 3. Until now a whole picture at codes 1 to 4 was black for it, and a lamp up to code 12 beside that.
  - Almost black too has the numbers that "Only true black" had in 3.4. A film whose black carries grain needs it now. Whoever had chosen it
    gets a stricter one too: a dark room at codes up to 8 is a picture.
  - Dark scenes too is as before.
  - It is not proven that the add-on was the one that switched the light off there. The projector's own DBLE may switch the laser off in nearly
    black pictures, whatever is set here, and so may another program such as XgimiDynamicEngine. A problem report sent right after the scene
    tells it: with the line "hal setScreenOnOff(0)" at that time it was Lumen OS, without it something else.
  - Checked by tests over pictures like those that projectors have delivered, not yet on a projector.
- 3.4: the light goes off only when the whole picture is really black. Before, a very dark scene with a dim lamp in it
  counted as black as well, and a film with many of them lost its light again and again. Two new rows under the switch:
  - Sensitivity: only true black (the new default), almost black too, or dark scenes too, which is exactly what 3.3 did.
  - Speed: soft (the light is dimmed before it goes and rises again) or instant (off at the second black frame, on with the
    first picture, no dimming).
  Whether you had it on or off stays. A new choice works at once.
- 3.3: the light fades out before it goes off and comes back softly. The row stands beside the projector's own DBLE rows
  and can be put on a remote button.

## What the Store says about 3.5

| language | text |
|---|---|
| en | Only true black, the default, now means what it says: the light goes off only when there is nothing in the picture, not even a faint light. What it took for black in 3.4 is now Almost black too, which suits films with grain. Dark scenes too stays as it was. The projector's own DBLE or another program for the laser may switch the light off as well. Checked by tests, not on a projector yet. |
| ar | الخيار الافتراضي «الأسود الحقيقي فقط» يعني الآن ما يقوله: ينطفئ الضوء فقط عندما لا يوجد شيء في الصورة، ولا حتى ضوء خافت. ما كان يعدّه أسود في 3.4 أصبح «القريب من الأسود أيضًا»، وهو مناسب للأفلام المحببة. «المشاهد المظلمة أيضًا» كما كان. قد يطفئ DBLE الخاص بالجهاز أو برنامج آخر الضوء أيضًا. تم التحقق بالاختبارات، وليس على جهاز عرض بعد. |
| be | «Толькі чысты чорны» (так па змаўчанні) цяпер значыць менавіта гэта: святло гасне, толькі калі ў выяве няма нічога, нават слабага агеньчыка. Тое, што ў 3.4 лічылася чорным, цяпер «І амаль чорны», гэта для фільмаў з зернем. «І цёмныя сцэны» без змен. Святло можа гасіць і ўласны DBLE праектара або іншая праграма. Праверана тэстамі, на праектары яшчэ не. |
| de | „Nur echtes Schwarz“, die Vorgabe, hält jetzt, was der Name sagt: Das Licht geht nur aus, wenn nichts im Bild ist, nicht einmal ein schwaches Licht. Was 3.4 für schwarz hielt, ist jetzt „Auch fast Schwarz“ und passt zu körnigen Filmen. „Auch dunkle Szenen“ bleibt. Auch das eigene DBLE des Projektors oder ein anderes Programm kann das Licht ausschalten. Durch Tests geprüft, noch nicht am Projektor. |
| es | «Solo negro real», la opción inicial, significa ahora lo que dice: la luz se apaga solo cuando no hay nada en la imagen, ni una luz tenue. Lo que 3.4 tomaba por negro es ahora «También casi negro», para películas con grano. «También escenas oscuras» sigue igual. El DBLE del proyector u otro programa también puede apagar la luz. Comprobado con pruebas, aún no en un proyector. |
| fr | « Noir réel seulement », le choix par défaut, tient parole : la lumière s'éteint seulement s'il n'y a rien dans l'image, pas même une faible lueur. Ce que 3.4 prenait pour du noir est désormais « Aussi presque noir », pour les films granuleux. Les scènes sombres ne changent pas. Le DBLE du projecteur ou un autre programme peut aussi l'éteindre. Vérifié par des tests, pas encore sur un projecteur. |
| it | «Solo nero vero», la scelta iniziale, ora mantiene ciò che dice: la luce si spegne solo se nell'immagine non c'è nulla, nemmeno una luce debole. Ciò che 3.4 prendeva per nero ora è «Anche quasi nero», adatto ai film con grana. «Anche scene scure» resta uguale. Anche il DBLE del proiettore o un altro programma può spegnere la luce. Verificato con test, non ancora su un proiettore. |
| ja | 初期設定の「完全な黒のみ」が名前どおりになりました。画面に何もなく、かすかな光さえないときだけ光源を消します。3.4で黒とみなしていた範囲は「ほぼ黒も」になり、粒子の多い映画に向きます。「暗いシーンも」はそのままです。プロジェクター自体のDBLEや別のプログラムが光源を消すこともあります。テストで確認済みですが、プロジェクターではまだ試していません。 |
| kk | Әдепкі «Тек нағыз қара» енді атына сай: жарық кескінде ештеңе, тіпті әлсіз жарық та болмағанда ғана сөнеді. 3.4 қара деп санағаны енді «Қараға жақыны да», ол түйіршікті фильмдерге сай. «Күңгірт көріністер де» өзгермеді. Жарықты проектордың өз DBLE функциясы немесе басқа бағдарлама да сөндіруі мүмкін. Тесттермен тексерілді, проекторда әлі жоқ. |
| ko | 기본값인 완전한 검은색만이 이제 이름 그대로입니다. 화면에 아무것도 없고 희미한 빛조차 없을 때만 광원이 꺼집니다. 3.4에서 검은색으로 보던 범위는 이제 거의 검은색도이며, 입자가 많은 영화에 맞습니다. 어두운 장면도는 그대로입니다. 프로젝터 자체의 DBLE이나 다른 프로그램이 광원을 끌 수도 있습니다. 테스트로 확인했으며 아직 프로젝터에서는 확인하지 않았습니다. |
| pl | „Tylko prawdziwa czerń”, ustawienie domyślne, znaczy teraz to, co mówi: światło gaśnie tylko wtedy, gdy na obrazie nie ma nic, nawet słabego światełka. To, co 3.4 brało za czerń, to teraz „Także prawie czerń”, dobre dla ziarnistych filmów. „Także ciemne sceny” bez zmian. Światło może wyłączać też DBLE projektora lub inny program. Sprawdzone testami, jeszcze nie na projektorze. |
| pt | «Só preto verdadeiro», a opção inicial, significa agora o que diz: a luz apaga-se apenas quando não há nada na imagem, nem uma luz ténue. O que a 3.4 tomava por preto é agora «Também quase preto», para filmes com grão. «Também cenas escuras» fica igual. O DBLE do projetor ou outro programa também pode apagar a luz. Verificado por testes, ainda não num projetor. |
| pt-BR | “Só preto real”, a opção padrão, agora significa o que diz: a luz se apaga apenas quando não há nada na imagem, nem uma luz fraca. O que a 3.4 tomava por preto agora é “Também quase preto”, para filmes com granulação. “Também cenas escuras” continua igual. O DBLE do projetor ou outro programa também pode apagar a luz. Verificado por testes, ainda não em um projetor. |
| ru | «Только чистый чёрный» (так по умолчанию) теперь значит именно это: свет гаснет, только когда на картинке нет ничего, даже слабого огонька. То, что считалось чёрным в 3.4, теперь называется «И почти чёрный» и подходит фильмам с зерном. «И тёмные сцены» без изменений. Свет может гасить и собственный DBLE проектора, и другая программа. Проверено тестами, на проекторе ещё нет. |
| tr | Varsayılan “Yalnızca gerçek siyah” artık adının dediği gibi: ışık yalnızca görüntüde hiçbir şey, zayıf bir ışık bile olmadığında söner. 3.4'ün siyah saydığı artık “Neredeyse siyah da” ve grenli filmlere uygundur. “Karanlık sahneler de” aynı kaldı. Projektörün kendi DBLE işlevi veya başka bir program da ışığı kapatabilir. Testlerle denetlendi, henüz projektörde değil. |
| uk | «Лише чистий чорний» (так за замовчуванням) тепер означає саме це: світло гасне, лише коли на зображенні немає нічого, навіть слабкого вогника. Те, що вважалося чорним у 3.4, тепер «І майже чорний», це для фільмів із зерном. «І темні сцени» без змін. Світло може гасити й власний DBLE проєктора або інша програма. Перевірено тестами, на проєкторі ще ні. |
| zh-CN | 默认的“仅纯黑”现在名副其实：只有画面中什么都没有，连微弱的光点也没有时，才关闭光源。3.4 视为全黑的范围现在是“包括接近全黑”，适合颗粒较重的影片。“包括暗场景”保持不变。投影仪自身的 DBLE 或其他程序也可能关闭光源。已通过测试验证，尚未在投影仪上验证。 |
| zh-TW | 預設的「僅純黑」現在名副其實：只有畫面中什麼都沒有，連微弱的光點也沒有時，才關閉光源。3.4 視為全黑的範圍現在是「包括接近全黑」，適合顆粒較重的影片。「包括暗場景」保持不變。投影機自身的 DBLE 或其他程式也可能關閉光源。已通過測試驗證，尚未在投影機上驗證。 |
