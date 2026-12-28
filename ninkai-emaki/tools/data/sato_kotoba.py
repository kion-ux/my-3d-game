"""里の人の台詞。say[誰][束] = [(日本語, English), …]

誰: 役の名（Yaku の id）/ child / old / 里の名 / any。束の意味は sato/Kotoba.java。
hanasu → kaesu → matome と ko_hanasu → ko_kaesu → ko_matome は、同じ番号どうしで一つの掛け合い。数を揃えること。
まだ無い仕組み（任務・師匠の伝授・泊まり）を、有るようには言わせない。
"""

ANY = {
    'greet': [('やあ', 'Hello there.'), ('こんにちは', 'Good day.'), ('おや、旅の人かい', 'Oh, a traveler?'), ('いい日和だね', 'Fine weather today.')],
    'greet_morning': [('おはようさん', 'Morning.'), ('早いね。朝餉は食べたかい', "You're up early. Eaten yet?"), ('朝の灯籠は、消えぎわがいちばん綺麗だよ', 'The lanterns are loveliest just as they go out.')],
    'greet_evening': [('お疲れさん。もう日が暮れるよ', "Long day? The sun's nearly down."), ('そろそろ灯がともる頃だ', "They'll be lighting the lanterns soon."), ('晩の支度をしないとね', 'Time to see about supper.')],
    'greet_night': [('こんばんは。足元に気をつけて', 'Evening. Mind your step.'), ('夜道は灯りのある方を行きなよ', 'Keep to the lit side of the road.')],
    'greet_rain': [('降ってきたね。軒を借りなよ', "It's coming down. Stand under the eaves."), ('傘もささずに、忍は丈夫だねえ', 'No umbrella? You shinobi are hardy folk.')],
    'warm': [('おお、あんたか！ よく来たね', "It's you! Good to see you."), ('いつも世話になってるよ', "We're in your debt, as always."), ('うちの子が、あんたの真似ばかりしてるよ', 'My little one keeps pretending to be you.')],
    'cold': [('……話すことはないよ', "...I've nothing to say to you."), ('あんたのした事は、里じゅう知ってる', 'The whole village knows what you did.'), ('近寄らないでおくれ', 'Keep your distance.')],
    'talk': [
        ('武器屋で刃を研いでもらうと、しばらく切れ味が変わるよ', 'Have the smith hone your blade. It cuts better for a while.'),
        ('チャクラが切れたら兵糧丸だ。薬屋に行けばある', "Out of chakra? Take a ration pill. The apothecary sells them."),
        ('巻物屋の親父と値段の勝負をしたことは？ 勝てば一割引きだ', 'Ever haggled with the scroll seller? Win, and he takes a tenth off.'),
        ('黒縄衆には気をつけな。肩に朱い縄を掛けた連中だ', "Watch for the Black Ropes. They wear a red rope over the shoulder."),
        ('火の見櫓から見る町は格別だよ', 'The view from the fire tower is something else.'),
        ('稲荷さまにはもうお参りしたかい', 'Have you paid your respects at the fox shrine?'),
        ('茶屋の縁台に座ってごらん。急ぐ気が失せるよ', "Sit on the teahouse bench a while. You'll forget why you were hurrying."),
        ('屋根の上に人影？ ああ、里の忍だ。見回りさ', "Someone on the roof? That'll be our shinobi, making the rounds."),
    ],
    'rain': [('この雨で紙の提灯が湿気るんだ', 'Rain like this gets into the paper lanterns.'), ('雨の日は火の用心が楽でいい', 'At least rain makes the fire watch easy.'), ('雨の日の雷遁は、ひときわ怖いね', 'Lightning arts are twice as frightening in the rain.')],
    'itai': [('いたっ！ 何をするんだ', 'Ow! What was that for?'), ('こら、悪ふざけはよしな', 'Hey, enough of that.')],
    'scared': [('ひいっ！', 'Eek!'), ('だ、誰か！ 門番を呼んでくれ！', 'S-somebody! Call the guards!'), ('こっちへ来るな！', 'Stay away from me!')],
    'back': [('……もう、大丈夫かな', '...Is it safe now?'), ('ああ、びっくりした', 'What a fright that was.')],
    'sleepy': [('ん……もう朝かい……', 'Mm... morning already...?'), ('むにゃ……団子、あと三つ……', 'Mmh... three more dumplings...'), ('すう……すう……', 'Zzz... zzz...')],
    # ---- 大人の立ち話。話す → 返す → まとめる
    'hanasu': [
        ('聞いたかい、街道でまた黒縄衆が出たって', 'Did you hear? The Black Ropes were on the road again.'),
        ('昨夜の灯籠壁、いつもより明るくなかった？', "Wasn't the lantern cliff brighter than usual last night?"),
        ('うちの大根、今年は太いよ', 'My radishes are fat this year.'),
        ('朱鷺さま、昨日も遅くまで灯がついてたね', "Lady Toki's lamp was burning late again."),
        ('屋根でどすんと音がしてさ', 'There was a thump on my roof.'),
        ('道場の子ら、いい声が出るようになった', 'The dojo kids are finding their voices.'),
        ('茶屋の団子、小さくなった気がしないか', "Do the teahouse dumplings look smaller to you?"),
        ('昨日、狐を見たよ。稲荷の石段で', 'I saw a fox yesterday, on the shrine steps.'),
        ('腰が痛くてねえ', 'My back is killing me.'),
        ('呉服屋に新しい反物が入ったって', 'The clothier has new cloth in.'),
        ('桜の古木に、花が一つだけ咲いてた', 'One single blossom on the old cherry tree.'),
        ('夜中に笛の音がしなかった？', 'Did you hear a whistle in the night?'),
    ],
    'kaesu': [
        ('門番が増えたのは、そのせいか', "So that's why there are more guards."),
        ('ああ、紙を張り替えたんだってさ', 'Ah, they replaced the paper.'),
        ('畑の自慢は、煮てからにしな', 'Brag once it is in the pot.'),
        ('里長も楽じゃないね', "It's no easy life, being the head."),
        ('猫だろう。いや、忍か', 'A cat, I suppose. Or a shinobi.'),
        ('朝から元気でうらやましいよ', 'So much energy so early. I envy them.'),
        ('気のせいさ。あんたの口が大きくなったんだ', "Nonsense. Your mouth got bigger."),
        ('おや、縁起がいいじゃないか', "Well now, that's good luck."),
        ('薬屋の塗り薬、あれはよく効くよ', "Try the apothecary's salve. It works."),
        ('朱の麻の葉だろう？ もう見てきたよ', 'The red hemp-leaf pattern? Already went to look.'),
        ('季節を間違えたかな。せっかちな花だ', 'Got the season wrong. An impatient flower.'),
        ('里の忍の合図さ。二つなら「異状なし」', "A shinobi signal. Two notes means all's well."),
    ],
    'matome': [
        ('しばらく一人で山へは行けないね', 'No going up the mountain alone for a while.'),
        ('どうりで、よく眠れなかったわけだ', 'No wonder I slept badly.'),
        ('なら一本持っていきな。煮て文句を言いにおいで', 'Then take one. Cook it and come complain.'),
        ('あとで栗でも届けようか', 'Maybe I will bring some chestnuts by.'),
        ('どっちでもいいから、瓦は割らないでほしいよ', 'Either way, I wish they would spare the tiles.'),
        ('そのうち、うちの倅も混ぜてもらうかな', 'Maybe I should send my boy along.'),
        ('言ったね。今度はあんたの奢りだ', "Oh, you'll be paying next time for that."),
        ('油揚げを供えておいたよ', 'I left some fried tofu for it.'),
        ('じゃあ帰りに寄ってみるか', "I'll stop by on my way home, then."),
        ('さすが、耳が早いね', 'You do hear everything first.'),
        ('まあ、咲いたもん勝ちだ', 'Well, it bloomed. That is what counts.'),
        ('それなら枕を高くして寝よう', 'Then I shall sleep soundly.'),
    ],
    # ---- 子どもの掛け合い
    'ko_hanasu': [
        ('ねえ、大きくなったら何になる？', 'Hey, what will you be when you grow up?'), ('きのう、カブトムシつかまえた！', 'I caught a rhino beetle yesterday!'), ('門番のおじちゃん、立ったまま寝てたよ', 'The gate guard was asleep standing up!'),
        ('印、むすべる？', 'Can you make hand signs?'), ('稲荷さまの鳥居、いくつあるか数えた？', 'Did you count the shrine gates?'), ('屋根、のぼったことある？', 'Ever climbed a roof?')],
    'ko_kaesu': [
        ('忍！ 屋根をぴょんぴょんするの', 'A shinobi! Hopping on roofs!'), ('みせて！ ……どこ？', 'Show me! ...Where is it?'), ('ちがうよ、目をとじて見張ってるんだよ', 'No, he guards with his eyes closed!'),
        ('こう？ ……指がつった', 'Like this? ...Ow, my finger.'), ('十まで数えたら、わからなくなった', 'I lost count after ten.'), ('ない。かあちゃんに怒られるもん', 'No. Mama would be mad.')],
    'ko_matome': [
        ('じゃあ、わたしは団子屋！', "Then I'll sell dumplings!"), ('……逃げちゃった', '...It got away.'), ('すごーい！', 'Wow!'),
        ('あはは、たこさんみたい！', 'Haha, you look like an octopus!'), ('じゃあ、いっしょに数えよ！', "Let's count together, then!"), ('ないしょで、こんどのぼろう', "Let's climb one. Secretly.")],
    'ko_tsukamaru': [('あーっ、つかまった！', 'Aah, got me!'), ('ずるい！ もう一回！', 'No fair! Again!'), ('いまのなし！', "That one didn't count!")],
    'ko_oni': [('よーし、つぎはぼくが鬼！', "All right, I'm it!"), ('まてー！', 'Come back here!'), ('いーち、にーい、さーん！', 'One, two, three!')],
}

HOMURA = {
    'talk': [
        ('焔ノ里の名は、あの断崖の灯籠から来てるんだ', 'Homura takes its name from the lanterns on that cliff.'),
        ('灯籠壁には千の提灯がある。数えた者は、まだいないがね', 'They say a thousand lanterns hang on the cliff. Nobody has finished counting.'),
        ('里長の館へは、石段を上がった一番奥だよ', "The head's hall is up the stone steps, at the very back."),
        ('うちの里は火遁の里さ。だから火の用心は、よその十倍うるさい', 'This is a village of fire arts. So we fuss about fire ten times more than anyone.'),
        ('井戸の水は滝から引いてる。冷たくてうまいよ', 'The well is fed by the waterfall. Cold and sweet.'),
        ('任務所は広場の近くだ。大きな掲示板が目印だよ', "The mission hall is near the plaza. Look for the big board."),
    ],
}

OLD = {
    'greet': [('ほっほ、若い者は足が速いのう', 'Ho ho, the young are quick on their feet.'), ('おや、見ない顔じゃな', "Well now, I don't know that face.")],
    'talk': [
        ('わしが若い頃は、灯籠はまだ三百じゃった', 'When I was young there were but three hundred lanterns.'),
        ('チャクラを練る時は、息を吐く方が大事じゃよ', 'When you gather chakra, it is the breathing out that matters.'),
        ('急ぐ者ほど、印を間違える', 'The ones in a hurry are the ones who fumble their signs.'),
        ('腰は曲がっても、手裏剣はまだ真っすぐ飛ぶぞ', 'My back is bent, but my shuriken still fly straight.'),
        ('長生きのこつ？ 逃げ足じゃ', 'The secret to long life? Quick feet.'),
    ],
}

CHILD = {
    'greet': [('あ、忍のひとだ！', 'Oh, a shinobi!'), ('ねえねえ、なにしてるの？', 'Hey, hey, what are you doing?'), ('こんにちはっ！', 'Hello!')],
    'greet_morning': [('おはよーっ！', 'Good morniiing!'), ('朝ごはん、おにぎりだった！', 'I had rice balls for breakfast!')],
    'greet_evening': [('もう帰らないと、かあちゃんが呼ぶの', 'Mama will call me home soon.'), ('からすが鳴いたら、かえるんだよ', 'When the crows caw, you go home.')],
    'greet_night': [('ねむい……', "I'm sleepy..."), ('灯籠、きれいだね', "The lanterns are pretty, aren't they?")],
    'greet_rain': [('みずたまり、とんだ！', 'I jumped the puddle!'), ('てるてる坊主、つくったのになあ', 'But I made a sunshine doll...')],
    'warm': [('わあ、きた！ ねえ術みせて！', 'You came! Show me a jutsu!'), ('ぼくね、あなたみたいな忍になる！', 'I will be a shinobi just like you!')],
    'cold': [('……こわいひとだ', '...It is the scary one.'), ('かあちゃんが、しゃべっちゃだめって', 'Mama says not to talk to you.')],
    'talk': [
        ('ねえ、水の上はしれる？ すごーい！', 'Can you run on water? Wow!'), ('屋根の上のおねえちゃん、手をふったら、ふりかえしてくれた！', 'I waved at the lady on the roof and she waved back!'),
        ('ひみつの抜け道、しってるけど、おしえない！', "I know a secret path, but I'm not telling!"), ('大きくなったら道場にいくの。えいっ、やあっ！', "I'll go to the dojo when I'm big. Hiyah!"),
        ('お団子はね、まんなかから食べるのがつうなんだよ', 'Real experts eat the middle dumpling first.'), ('鬼ごっこする？ ……忍はだめ。はやすぎるもん', "Wanna play tag? ...No, shinobi are too fast."),
    ],
    'rain': [('かえるさん、いた！', 'I found a frog!'), ('ぬれちゃった。えへへ', "I'm all wet. Hehe.")],
    'itai': [('うわーん！ いたいよお！', 'Waaah! That hurts!'), ('なんでぶつの！', 'Why did you hit me!')],
    'scared': [('うわあああん！', 'Waaaah!'), ('かあちゃーん！', 'Mamaaa!')],
    'back': [('もう、いない……？', 'Is it gone...?'), ('な、泣いてないもん', "I-I'm not crying.")],
    'sleepy': [('すやすや……', 'Zzz...'), ('むにゃ……ぼくが鬼……', "Mmh... I'm it...")],
}

SAY = {
    'any': ANY, 'homura': HOMURA, 'old': OLD, 'child': CHILD,
    'souji': {
        'greet': [('おっと、砂がかかるよ', "Careful, you'll get dusty."), ('掃いたそばから花びらが落ちてくるんだ', 'I sweep, and down come more petals.')],
        'talk': [('掃除はね、端からやるんだ。真ん中は最後', 'Sweep from the edges in. The middle comes last.'), ('忍の足跡だけは掃けないんだよ。残ってないからね', "Can't sweep up a shinobi's footprints. They leave none."), ('この箒、もう七本目さ', 'This is my seventh broom.')],
    },
    'hyakushou': {
        'greet': [('おう、畑は踏まんでくれよ', 'Hey, mind the crops.'), ('精が出るだろう', 'Hard at it, as you see.')],
        'talk': [('土ってのは、返してやると喜ぶんだ', 'Soil likes to be turned over.'), ('土遁の先生が来ると、畑が一晩で広がるんだがなあ', 'When an earth master visits, the field doubles overnight.'), ('案山子に手裏剣の稽古をした奴がいる。穴だらけだ', 'Someone used my scarecrow for shuriken practice. Full of holes.'), ('今年の麦はいい色だ', 'The wheat has a fine color this year.')],
    },
    'okami': {
        'greet': [('ようこそお越しくださいました', 'Welcome, welcome.'), ('お疲れでしょう。どうぞ上がって', 'You must be tired. Do come in.')],
        'greet_night': [('まあ、こんな夜更けに。さ、中へ', 'At this hour! Come in, come in.')],
        'warm': [('お帰りなさいまし', 'Welcome back.')],
        'talk': [('二階の窓から、灯籠壁がよく見えますよ', 'You can see the lantern cliff from upstairs.'), ('旅の忍がね、宿賃の代わりに屋根を直していったんですよ', 'A traveling shinobi once fixed the roof to pay for his room.'), ('お客さまのお支度は、まだ途中でして。ゆっくり見ていってくださいな', 'We are still readying the guest rooms. Please, have a look around.'), ('囲炉裏の火は、祖母の代から絶やしたことがありません', "That hearth has not gone out since my grandmother's day.")],
    },
    'ninmu_uke': {
        'greet': [('任務所へようこそ', 'Welcome to the mission hall.'), ('ああ、少し待って。この行だけ書いてしまうから', 'One moment. Let me finish this line.')],
        'talk': [('掲示板は、いま張り替えの最中なんだ。受けられるようになるまで待ってほしい', 'We are re-posting the board. You cannot take missions just yet.'), ('等級はDからS。Dは猫探し、Sは……生きて帰った者が少ない', 'Ranks run from D to S. D is lost cats. S... few come back.'), ('報告書は三行で。長い話は茶屋でどうぞ', 'Reports in three lines. Long stories go to the teahouse.'), ('筆を持つほうが、刀より肩が凝るよ', 'A brush stiffens the shoulder more than a sword.')],
    },
    'satoosa': {
        'greet': [('よく来た。灯堂朱鷺だ', 'You are welcome here. I am Todo Toki.'), ('楽にしてくれ。ここでは皆が客だ', 'Be at ease. All are guests here.')],
        'greet_night': [('夜の灯は良い。人の顔が、昼より正直に見える', 'I like lamplight. It shows faces more honestly than the sun.')],
        'warm': [('そなたの足音は覚えた。軽くなったな', 'I know your step now. It has grown lighter.')],
        'cold': [('そなたの噂は聞いている。灯に照らされて恥じぬ歩き方をせよ', 'I have heard of you. Walk so that you need not fear the light.')],
        'talk': [
            ('この壁の灯籠は、里を出たまま戻らぬ者の数だ。だから消さぬ', 'Each lantern stands for one who left and never returned. That is why we keep them lit.'),
            ('火は、囲えば飯を炊き、放てば山を焼く。術も同じだ', 'Fire fenced in cooks a meal. Fire let loose burns a mountain. Jutsu is the same.'),
            ('黒縄衆が街道に縄を張っている。旅をするなら備えよ', 'The Black Ropes are on the roads. If you travel, go prepared.'),
            ('強い忍はいくらでも居る。灯を守れる忍は、少ない', 'Strong shinobi are common. Those who can keep a flame are few.'),
        ],
        'kawasu': [('ほう、試したな', 'Testing me, are you?'), ('その間合いでは、灯の芯も切れぬ', 'From there you could not trim a wick.')],
        'back': [('気は済んだか', 'Satisfied?')],
    },
    'shishou': {
        'greet': [('うむ。良い足運びだ', 'Mm. Good footwork.'), ('見ていくか。邪魔はするなよ', "Watch if you like. Don't get in the way.")],
        'talk': [
            ('刃は受けるな、弾け。来る寸前に手を合わせるのだ', "Don't just block the blade. Turn it, at the last instant."),
            ('打ち込み木人を相手にせよ。あれは嘘をつかん', 'Train with the wooden man. It never lies.'),
            ('印は手で結ぶのではない。腰で結ぶ', 'Signs are not made with the hands. They are made with the hips.'),
            ('伝授はまだ先だ。まずは己の術を使い込め', 'My teaching must wait. First, wear in the arts you have.'),
            ('退くことを恥じるな。退き方を恥じよ', 'There is no shame in retreat. Only in retreating badly.'),
        ],
        'oshie': [('腰が高い！', 'Your hips are too high!'), ('引き手を忘れるな', "Don't forget the pulling hand!"), ('声が小さい！', 'I cannot hear you!'), ('よし、今のだ', 'Good. That one.'), ('拍を聞け。隣と揃えよ', 'Hear the beat. Match the one beside you.'), ('目線を落とすな', 'Eyes up!')],
        'kawasu': [('甘い', 'Too slow.'), ('殺気が先に届いておるぞ', 'Your intent arrived before you did.')],
        'back': [('まだまだじゃな', 'A long way to go yet.')],
    },
    'deshi': {
        'greet': [('お、押忍！', 'O-osu!'), ('いま稽古中です！', "I'm in training!")],
        'talk': [('突き千本、まだ半分です……', 'A thousand punches. Halfway there...'), ('師匠、目をつぶってても見てるんです。怖い', 'Master sees everything, even with his eyes shut. It is scary.'), ('いつか水の上を走ってみせます！', "I'll run on water someday, you'll see!"), ('印の順番、寝言で言ってたって笑われました', 'They say I recite hand signs in my sleep.'), ('木人に三回負けました', 'I lost to the wooden man. Three times.')],
        'itai': [('うわっ！ ……い、今のは避けられました', 'Whoa! ...I, uh, could have dodged that.')],
    },
    'monban': {
        'greet': [('ようこそ、焔ノ里へ', 'Welcome to Homura.'), ('通ってよし', 'You may pass.'), ('ご苦労。変わりはないか', 'Good day. All quiet on the road?')],
        'greet_night': [('夜分にご苦労。灯のある道を行け', 'Late to be out. Keep to the lit road.')],
        'greet_rain': [('この雨の中を来たか。早く入れ', 'You came through this rain? Get inside.')],
        'warm': [('これは。どうぞ、お通りを', 'It is you. Please, go right through.')],
        'cold': [('……見ているぞ', '...I have my eye on you.'), ('妙な真似をするなよ', 'No funny business.')],
        'talk': [('里の中で刃を抜くな。三度目は許さん', 'No drawing steel in the village. There is no third warning.'), ('大通りをまっすぐ行けば広場だ', 'Straight up the main street to the plaza.'), ('異状なし。……退屈こそが門番の誉れだ', 'All quiet. ...For a gate guard, boredom is glory.'), ('黒縄の連中は、夜に縄で塀を越えてくる', 'The Black Ropes come over the wall at night, on ropes.'), ('立ったまま寝る技なら、教えてやれるぞ', 'I could teach you to sleep standing up.')],
        'itai': [('おい、何をする！', 'Hey! What do you think you are doing!'), ('次は無いぞ', 'Do not try that again.')],
        'shirizoku': [('くっ……ここは任せた！', 'Kh... I leave this to you!')],
        'back': [('面目ない。持ち場に戻った', 'My apologies. Back at my post.')],
    },
    'sato_no_shinobi': {
        'greet': [('……', '...'), ('見回り中だ', 'On patrol.'), ('その歩き方、同業か', 'That walk. You are one of us?')],
        'warm': [('頼りにしている', 'We count on you.')],
        'cold': [('屋根の上から、ずっと見ていた', 'I have been watching you from the rooftops.')],
        'talk': [('屋根は道だ。地面は、混む', 'Roofs are roads. The ground gets crowded.'), ('瓦は端を踏め。真ん中は鳴る', 'Step on the edge of a tile. The middle talks.'), ('昨夜は北の森に縄の跡があった', 'There were rope marks in the north woods last night.'), ('瞬身は着地で決まる。跳ぶことは誰でもできる', 'A body flicker is made at the landing. Anyone can jump.'), ('……猫に見つかった。鍛え直しだ', '...A cat spotted me. Back to training.')],
        'itai': [('……二度は言わない。やめろ', '...I will say this once. Stop.')],
        'shirizoku': [('……ここまでか', '...This is as far as I go.')],
        'back': [('戻った。異状は', 'I am back. Report.')],
    },
}

NA = {
    'm': ('弥助 庄吉 太兵衛 源次 伝蔵 権六 喜平 佐吉 茂平 留吉 清六 五郎八 甚八 与作 仁助 宗太 長次 亀吉 久蔵 平太 銀平 新吉 市松 孫六 勘太 辰五郎 寅松 熊造 竹松 岩吉 利八 文太 左平 嘉助 徳松 常吉 万作 福松 六助 藤兵衛',
          'Yasuke Shokichi Tahei Genji Denzo Gonroku Kihei Sakichi Mohei Tomekichi Seiroku Gorohachi Jinpachi Yosaku Nisuke Sota Choji Kamekichi Kyuzo Heita Ginpei Shinkichi Ichimatsu Magoroku Kanta Tatsugoro Toramatsu Kumazo Takematsu Iwakichi Rihachi Bunta Sahei Kasuke Tokumatsu Tsunekichi Mansaku Fukumatsu Rokusuke Tobei'),
    'f': ('お松 お梅 お竹 お菊 お春 お夏 お秋 お冬 お絹 お糸 お千代 お加代 お滝 お蝶 お鈴 お澄 お町 お文 お里 お雪 お花 お藤 お桐 お栄 お峰 お咲 お浜 お静 お袖 お六 お紺 お駒 お福 お露 お鶴 お品 お市 お蘭 お沢 お結',
          'Omatsu Oume Otake Okiku Oharu Onatsu Oaki Ofuyu Okinu Oito Ochiyo Okayo Otaki Ocho Osuzu Osumi Omachi Ofumi Osato Oyuki Ohana Ofuji Okiri Oei Omine Osaki Ohama Oshizu Osode Oroku Okon Okoma Ofuku Otsuyu Otsuru Oshina Oichi Oran Osawa Oyui'),
    'c': ('豆吉 千太 三吉 小梅 おはな 松坊 竹坊 寅坊 ちよ みよ さよ こたま こはる ひな すず なつ あき ゆき とめ 一太 二太 長太 金坊 銀坊 権太 彦一 小鈴 まつ うめ いと はる もも ふじ かよ きく よね 太一 勇吉 福坊 つゆ',
          'Mamekichi Senta Sankichi Koume Ohana Matsubo Takebo Torabo Chiyo Miyo Sayo Kotama Koharu Hina Suzu Natsu Aki Yuki Tome Ichita Futa Chota Kinbo Ginbo Gonta Hikoichi Kosuzu Matsu Ume Ito Haru Momo Fuji Kayo Kiku Yone Taichi Yukichi Fukubo Tsuyu'),
}

OSA = {'homura': ('灯堂 朱鷺', 'Todo Toki'), 'hayate': ('風早 沙羅', 'Kazahaya Sara'), 'ikazuchi': ('雷門 玄', 'Raimon Gen'), 'iwao': ('岩峰 塊', 'Iwamine Kai'), 'mio': ('水無瀬 澄', 'Minase Sumi')}

YAKU = {'satobito': ('里人', 'Villager'), 'souji': ('掃き手', 'Sweeper'), 'hyakushou': ('百姓', 'Farmer'), 'okami': ('女将', 'Innkeeper'), 'ninmu_uke': ('任務受付', 'Mission Clerk'), 'satoosa': ('里長', 'Village Head'),
        'shishou': ('師匠', 'Master'), 'deshi': ('弟子', 'Apprentice'), 'monban': ('門番', 'Gate Guard'), 'sato_no_shinobi': ('里の忍', 'Village Shinobi')}

# 里や町に入った時の題字の下
SUB = {'homura': ('千の灯籠が守る、火の里', 'Village of Fire, kept by a thousand lanterns')}
KIND = {'hidden_village': ('隠れ里', 'Hidden Village'), 'town': ('町', 'Town'), 'village': ('村', 'Village'), 'camp': ('陣', 'Camp'), 'fort': ('砦', 'Fort')}
