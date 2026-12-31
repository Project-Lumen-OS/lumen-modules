# Turn off light on black frames for Lumen OS (Store module)

- 3.5: a tester wrote twice that the light goes off in very dark scenes with "Only true black". The numbers and their reasons stand in Choice.java.
  - Only true black, the default, takes a picture for black only when no pixel of the capture is above code 4 of 255 and at most 1000 of its
    230400 pixels are at 2 to 4, which is what weak grain leaves in the black of a stream. Until now a whole picture at codes 1 to 4 was black
    for it, and a lamp up to code 12 beside that.
  - Whoever never chose a step will see the light stay on in fades whose black has more grain than that, where 3.4 switched it off. Almost
    black too has the numbers that "Only true black" had in 3.4 and brings that back. Whoever had chosen it gets a stricter one too: a dark
    room at codes up to 8 is a picture.
  - A light that is only a few pixels of a 4K picture can still be missed, because the capture makes one pixel of 36.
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
| en | Only true black, the default, is stricter: a faint light in the picture keeps the light on, though a single tiny one can be missed. If a film or stream has grain in its black, the light may stay on in fades where 3.4 switched it off. Almost black too now does what 3.4 did by default. The projector's own DBLE or another program may switch the light off too. Checked by tests, not on a projector yet. |
| ar | أصبح الخيار الافتراضي «الأسود الحقيقي فقط» أكثر صرامة: الضوء الخافت في الصورة يبقي الإضاءة، لكن قد تفوته نقطة واحدة صغيرة جدًا. إذا كان في سواد الفيلم أو البث تحبب، فقد تبقى الإضاءة أثناء التلاشي حيث كان 3.4 يطفئها. «القريب من الأسود أيضًا» يفعل الآن ما كان 3.4 يفعله افتراضيًا. قد يطفئها DBLE الخاص بالجهاز أو برنامج آخر أيضًا. تم التحقق بالاختبارات، وليس على جهاز عرض بعد. |
| be | «Толькі чысты чорны» (так па змаўчанні) стаў больш строгі: слабы агеньчык у выяве пакідае святло ўключаным, хоць адну драбнюткую кропку можна прапусціць. Калі ў чорным фільма ці стрыму ёсць зерне, святло можа гарэць у зацямненнях, дзе 3.4 яго гасіла. Як 3.4 па змаўчанні, цяпер працуе «І амаль чорны». Гасіць святло можа і DBLE праектара або іншая праграма. Праверана тэстамі, на праектары яшчэ не. |
| de | „Nur echtes Schwarz“ (Vorgabe) ist strenger: Schwaches Licht im Bild hält das Licht an, ein winziges kann übersehen werden. Hat das Schwarz eines Films oder Streams Körnung, kann es beim Abblenden anbleiben, wo 3.4 es ausschaltete. „Auch fast Schwarz“ ist die Vorgabe aus 3.4. Auch das DBLE des Projektors oder ein anderes Programm kann es ausschalten. Durch Tests geprüft, noch nicht am Projektor. |
| es | «Solo negro real» (inicial) es más estricta: una luz tenue en la imagen mantiene la luz encendida, aunque una muy pequeña puede escapar. Si el negro de una película o stream tiene grano, puede seguir encendida en fundidos donde 3.4 la apagaba. «También casi negro» es la inicial de 3.4. El DBLE del proyector u otro programa también puede apagarla. Comprobado con pruebas, aún no en un proyector. |
| fr | « Noir réel seulement » (par défaut) est plus strict : une faible lueur garde la lumière allumée, une minuscule peut échapper. Si le noir d'un film ou d'un flux a du grain, elle peut rester allumée dans des fondus où 3.4 l'éteignait. « Aussi presque noir » est le défaut de 3.4. Le DBLE du projecteur ou un autre programme peut aussi l'éteindre. Vérifié par des tests, pas encore sur un projecteur. |
| it | «Solo nero vero» (scelta iniziale) è più severa: una luce debole nell'immagine tiene accesa la luce, una piccolissima può sfuggire. Se il nero di un film o di uno stream ha grana, può restare accesa in dissolvenze dove 3.4 la spegneva. «Anche quasi nero» è la scelta iniziale di 3.4. Anche il DBLE del proiettore o un altro programma può spegnerla. Verificato con test, non ancora su un proiettore. |
| ja | 初期設定の「完全な黒のみ」が厳しくなりました。画面にかすかな光があれば光源は点灯したままです（ごく小さな光1つは見落とすことがあります）。映画や配信の黒に粒子があると、3.4では消えていたフェードでも点灯したままのことがあります。3.4の初期設定と同じ動作は「ほぼ黒も」です。プロジェクター自体のDBLEや別のプログラムが光源を消すこともあります。テストで確認済みですが、プロジェクターではまだ試していません。 |
| kk | Әдепкі «Тек нағыз қара» қаталдау болды: кескіндегі әлсіз жарық жарықты қосулы қалдырады, бірақ жалғыз өте кішкентай нүкте байқалмауы мүмкін. Фильмнің не стримнің қарасында түйіршік болса, 3.4 сөндірген қараюларда жарық жанып тұруы мүмкін. 3.4 әдепкісі енді «Қараға жақыны да». Оны проектордың DBLE-сі не басқа бағдарлама да сөндіруі мүмкін. Тесттермен тексерілді, проекторда әлі жоқ. |
| ko | 기본값인 완전한 검은색만이 더 엄격해졌습니다. 화면에 희미한 빛이 있으면 광원이 켜져 있지만, 아주 작은 빛 하나는 놓칠 수 있습니다. 영화나 스트리밍의 검은색에 입자가 있으면 3.4에서 꺼지던 페이드에서도 켜져 있을 수 있습니다. 3.4의 기본 동작은 이제 거의 검은색도입니다. 프로젝터 자체의 DBLE이나 다른 프로그램이 광원을 끌 수도 있습니다. 테스트로 확인했으며 아직 프로젝터에서는 확인하지 않았습니다. |
| pl | „Tylko prawdziwa czerń” (domyślna) jest surowsza: słabe światełko na obrazie zostawia światło włączone, choć jedno malutkie może umknąć. Jeśli czerń filmu lub streamu ma ziarno, światło może świecić w ściemnieniach, w których 3.4 je gasiło. „Także prawie czerń” to ustawienie domyślne z 3.4. Może je gasić też DBLE projektora lub inny program. Sprawdzone testami, jeszcze nie na projektorze. |
| pt | «Só preto verdadeiro» (opção inicial) é mais rigorosa: uma luz ténue na imagem mantém a luz ligada, mas uma só, muito pequena, pode escapar. Se o preto de um filme ou stream tiver grão, pode ficar ligada em transições onde a 3.4 a apagava. «Também quase preto» é a opção inicial da 3.4. O DBLE do projetor ou outro programa também pode apagá-la. Verificado por testes, ainda não num projetor. |
| pt-BR | “Só preto real” (padrão) ficou mais rigorosa: uma luz fraca na imagem mantém a luz acesa, mas uma só, bem pequena, pode escapar. Se o preto de um filme ou streaming tiver granulação, ela pode ficar acesa em fades em que a 3.4 a apagava. “Também quase preto” é o padrão da 3.4. O DBLE do projetor ou outro programa também pode apagá-la. Verificado por testes, ainda não em um projetor. |
| ru | «Только чистый чёрный» (по умолчанию) стал строже: слабый огонёк на картинке оставляет свет включённым, хотя одну крошечную точку можно пропустить. Если в чёрном фильма или стрима есть зерно, свет может гореть в затемнениях, где 3.4 его гасила. Как 3.4 по умолчанию, теперь работает «И почти чёрный». Гасить свет может и DBLE проектора, и другая программа. Проверено тестами, на проекторе ещё нет. |
| tr | Varsayılan “Yalnızca gerçek siyah” daha katı: görüntüdeki zayıf bir ışık projektörün ışığını açık tutar, tek bir minik nokta kaçabilir. Filmin veya yayının siyahında gren varsa, 3.4'ün söndürdüğü kararmalarda ışık açık kalabilir. “Neredeyse siyah da” 3.4'ün varsayılanıdır. Projektörün kendi DBLE işlevi veya başka bir program da ışığı kapatabilir. Testlerle denetlendi, henüz projektörde değil. |
| uk | «Лише чистий чорний» (за замовчуванням) став суворішим: слабкий вогник на зображенні залишає світло ввімкненим, хоча одну крихітну цятку можна пропустити. Якщо в чорному фільму чи стриму є зерно, світло може горіти в затемненнях, де 3.4 його гасила. Як 3.4 за замовчуванням, тепер працює «І майже чорний». Гасити світло може й DBLE проєктора або інша програма. Перевірено тестами, на проєкторі ще ні. |
| zh-CN | 默认的“仅纯黑”更加严格：画面中有微弱的光点时光源保持点亮，但单个极小的光点可能被漏掉。如果影片或流媒体的黑色中带有颗粒，在 3.4 会关闭光源的淡出中，现在可能仍然点亮。“包括接近全黑”现在的效果与 3.4 的默认设置相同。投影仪自身的 DBLE 或其他程序也可能关闭光源。已通过测试验证，尚未在投影仪上验证。 |
| zh-TW | 預設的「僅純黑」更加嚴格：畫面中有微弱的光點時光源保持點亮，但單一極小的光點可能被漏掉。如果影片或串流的黑色中帶有顆粒，在 3.4 會關閉光源的淡出中，現在可能仍然點亮。「包括接近全黑」現在的效果與 3.4 的預設設定相同。投影機自身的 DBLE 或其他程式也可能關閉光源。已通過測試驗證，尚未在投影機上驗證。 |
