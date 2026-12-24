// Generated from 网页版/fitness-tracker.html by 网页版/lianji-web/sync_core.py. Do not edit: change the
// CORE block in the page and run sync_core.py again.
/* The page's pure rules: formatting, the exercise library, stats, tips, energy, diet totals and the AI
   prompts. Shared with the coach function (lianji-web/sync_core.py copies this block) and checked
   against core-tests/golden.mjs. Data comes only from src: workouts(), body(), meals(), profile(),
   and optionally today() as YYYY-MM-DD, the user's own date when this runs on the server. */
function lianjiCore(src){
const P=()=>src.profile();
const NOW=()=>src.today?pd(src.today()):new Date();
const num=v=>{if(v===''||v==null)return null;const n=Number(String(v).replace(',','.'));return Number.isFinite(n)?n:null;};
const fmt=(n,d=1)=>{if(n==null||!Number.isFinite(+n))return '—';return (+n).toLocaleString('zh-CN',{maximumFractionDigits:d});};
const fmtInt=n=>Math.round(+n||0).toLocaleString('zh-CN');
const fmtK=n=>n>=1000?(n/1000).toLocaleString('zh-CN',{maximumFractionDigits:1})+'k':String(Math.round(n));
const sign=(n,d=1)=>(n>0?'+':n<0?'−':'±')+fmt(Math.abs(n),d);
const pad=n=>String(n).padStart(2,'0');
const ymd=d=>`${d.getFullYear()}-${pad(d.getMonth()+1)}-${pad(d.getDate())}`;
const todayStr=()=>ymd(NOW());
const pd=s=>{const [y,m,d]=String(s).split('-').map(Number);return new Date(y,(m||1)-1,d||1);};
const addDays=(d,n)=>{const x=new Date(d.getFullYear(),d.getMonth(),d.getDate());x.setDate(x.getDate()+n);return x;};
const mondayOf=d=>addDays(d,-((d.getDay()+6)%7));
const daysBetween=(a,b)=>Math.round((pd(b)-pd(a))/864e5);
const WD=['周日','周一','周二','周三','周四','周五','周六'];
const md2=d=>`${d.getMonth()+1}/${d.getDate()}`;
const fmtTime=ts=>{const d=new Date(ts);return `${d.getMonth()+1}月${d.getDate()}日 ${pad(d.getHours())}:${pad(d.getMinutes())}`;};
/* ---------- domain ---------- */
/* Exercise names are the Android app's built-in library (GymLog/exercise-library), the same list on phone and web.
   FITLIB rows: [library id, name, category, flags ('b' on a barbell, 't' held for time), other names joined by '|'].
   Regenerate with lianji-web/sync_library.py after the library changes. */
const FITLIB=/*FITLIB:BEGIN*/[["bench-press","杠铃卧推","chest","b","卧推|平板卧推|杠铃平板卧推"],["incline-bench-press","上斜杠铃卧推","chest","b","上斜卧推"],["decline-bench-press","下斜杠铃卧推","chest","b","下斜卧推"],["dumbbell-chest-press","哑铃卧推","chest","",""],["incline-dumbbell-press","上斜哑铃卧推","chest","",""],["dumbbell-decline-press","下斜哑铃卧推","chest","",""],["dumbbell-fly","哑铃飞鸟","chest","",""],["incline-dumbbell-fly","上斜哑铃飞鸟","chest","",""],["cable-crossover","龙门架夹胸","chest","","绳索飞鸟|龙门架飞鸟|绳索夹胸"],["cable-fly-high-to-low","高位绳索夹胸","chest","",""],["cable-fly-low-to-high","低位绳索夹胸","chest","",""],["pec-deck","蝴蝶机夹胸","chest","","蝴蝶机飞鸟|器械夹胸"],["chest-press-machine","坐姿推胸机","chest","","器械推胸"],["smith-machine-bench-press","史密斯卧推","chest","",""],["plate-loaded-incline-chest-press","悍马上斜推胸","chest","","上斜器械推胸"],["push-up","俯卧撑","chest","","伏地挺身"],["incline-push-up","上斜俯卧撑","chest","",""],["decline-push-up","下斜俯卧撑","chest","",""],["wide-push-up","宽距俯卧撑","chest","",""],["knee-push-up","跪姿俯卧撑","chest","",""],["dips","双杠臂屈伸","chest","",""],["assisted-dip-machine","辅助臂屈伸机","chest","",""],["dumbbell-pullover","哑铃仰卧上拉","chest","",""],["barbell-floor-press","杠铃地板卧推","chest","b","地板卧推"],["wide-grip-bench-press","宽握杠铃卧推","chest","b","宽握卧推"],["barbell-pullover","杠铃仰卧上拉","chest","b",""],["dumbbell-floor-press","哑铃地板卧推","chest","",""],["dumbbell-squeeze-press","哑铃挤压卧推","chest","",""],["kettlebell-press","壶铃卧推","chest","",""],["paused-bench-press","暂停卧推","chest","b","停顿卧推"],["spoto-press","离胸停顿卧推","chest","b","Spoto 卧推|斯波托卧推"],["standing-cable-chest-press","站姿绳索推胸","chest","",""],["smith-machine-incline-press","史密斯上斜卧推","chest","",""],["archer-push-up","弓箭手俯卧撑","chest","",""],["deficit-push-up","赤字俯卧撑","chest","","深度俯卧撑"],["clap-push-up","击掌俯卧撑","chest","",""],["band-chest-press","弹力带推胸","chest","","弹力绳推胸"],["suspension-chest-press","悬挂带推胸","chest","","TRX推胸|TRX俯卧撑"],["wall-push-up","靠墙俯卧撑","chest","","墙壁俯卧撑"],["hindu-push-up","印度俯卧撑","chest","","印度式俯卧撑"],["medicine-ball-chest-pass","药球胸前推掷","chest","","药球推胸"],["neutral-dumbbell-press","对握哑铃卧推","chest","","中立握哑铃卧推"],["neutral-incline-dumbbell-press","上斜对握哑铃卧推","chest","",""],["single-arm-dumbbell-press","单臂哑铃卧推","chest","","单手哑铃卧推"],["single-arm-floor-press","单臂哑铃地板卧推","chest","",""],["alternating-dumbbell-press","交替哑铃卧推","chest","",""],["smith-decline-bench-press","史密斯下斜卧推","chest","","下斜史密斯卧推"],["smith-close-grip-press","史密斯窄距卧推","chest","","窄握史密斯卧推"],["single-arm-chest-machine","单臂器械推胸","chest","","单边推胸机"],["single-arm-cable-press","单臂绳索推胸","chest","","单臂龙门架推胸"],["single-arm-cable-fly","单臂绳索夹胸","chest","","单臂飞鸟"],["decline-dumbbell-fly","下斜哑铃飞鸟","chest","",""],["incline-squeeze-press","上斜哑铃挤压卧推","chest","",""],["weighted-dips","负重双杠臂屈伸","chest","","负重臂屈伸"],["weighted-push-up","负重俯卧撑","chest","",""],["staggered-push-up","错位俯卧撑","chest","","前后手俯卧撑"],["pull-up","引体向上","back","",""],["chin-up","反手引体向上","back","",""],["wide-grip-pull-up","宽握引体向上","back","",""],["neutral-grip-pull-up","对握引体向上","back","",""],["assisted-pull-up","辅助引体向上","back","",""],["negative-pull-up","离心引体向上","back","",""],["lat-pulldown","高位下拉","back","","宽握高位下拉|宽距高位下拉|正握高位下拉"],["close-grip-lat-pulldown","窄握高位下拉","back","","窄距高位下拉|V把下拉"],["reverse-grip-lat-pulldown","反握高位下拉","back","","反手高位下拉"],["straight-arm-pulldown","直臂下压","back","","直臂下拉|绳索直臂下压"],["seated-cable-row","坐姿绳索划船","back","","低位划船|坐姿绳索拉背|坐姿划船"],["single-arm-cable-row","单臂绳索划船","back","","单手绳索划船|单边绳索划船"],["machine-row","坐姿划船机","back","","器械划船"],["machine-high-row","高位划船机","back","",""],["bent-over-row","杠铃俯身划船","back","b","杠铃划船"],["pendlay-row","潘德雷划船","back","b",""],["dumbbell-row","单臂哑铃划船","back","","单手哑铃划船|哑铃划船"],["chest-supported-dumbbell-row","俯卧上斜哑铃划船","back","","胸托划船"],["t-bar-row","T 杠划船","back","b","T杠划船"],["chest-supported-t-bar-row","胸托 T 杠划船","back","",""],["inverted-row","反向划船","back","b",""],["deadlift","杠铃硬拉","back","b","硬拉|传统硬拉"],["rack-pull","架上硬拉","back","b","架上拉"],["back-extensions","山羊挺身","back","","罗马椅挺身|背伸"],["superman","超人式","back","",""],["shrugs","杠铃耸肩","back","b","耸肩"],["dumbbell-shrug","哑铃耸肩","back","",""],["reverse-grip-barbell-row","反手杠铃划船","back","b","反握杠铃划船"],["meadows-row","地雷管单臂划船","back","b","梅多斯划船"],["seal-row","海豹划船","back","",""],["renegade-row","叛逆者划船","back","",""],["kettlebell-row","壶铃划船","back","",""],["deficit-deadlift","赤字硬拉","back","b","站高硬拉"],["machine-pullover","坐姿器械上拉","back","","器械套头|套头机"],["smith-machine-bent-over-row","史密斯俯身划船","back","","史密斯划船"],["smith-machine-shrug","史密斯耸肩","back","",""],["cable-shrug","绳索耸肩","back","",""],["feet-elevated-inverted-row","抬脚反向划船","back","b",""],["muscle-up","双力臂","back","","单杠双力臂"],["dead-hang","单杠悬垂","back","t","死悬|悬垂"],["band-row","弹力带划船","back","","弹力绳划船|坐姿弹力带划船"],["band-lat-pulldown","弹力带高位下拉","back","","弹力带下拉"],["suspension-row","悬挂带划船","back","","TRX划船|悬挂划船"],["scap-pulls","肩胛引体向上","back","","肩胛下沉引体"],["superman-pulldown","俯卧超人下拉","back","","徒手高位下拉"],["backpack-row","背包俯身划船","back","","背包划船"],["towel-row","毛巾划船","back","",""],["shoulder-blade-squeezes","站姿肩胛后缩","back","","夹肩胛骨"],["single-arm-cable-lat-pulldown","单臂高位下拉","back","","单臂绳索下拉|单手高位下拉|单臂绳索高位下拉"],["weighted-pull-up","负重引体向上","back","","负重引体"],["weighted-chin-up","负重反手引体向上","back","",""],["close-pull-up","窄握引体向上","back","","窄距引体"],["band-assisted-pull-up","弹力带辅助引体向上","back","","弹力带引体"],["neutral-lat-pulldown","对握高位下拉","back","","中立握下拉"],["half-kneeling-pulldown","跪姿双绳索下拉","back","","跪姿高位下拉"],["single-arm-straight-pulldown","单臂直臂下压","back","",""],["wide-cable-row","宽握坐姿划船","back","","宽距绳索划船"],["underhand-cable-row","反握坐姿划船","back","","反手绳索划船"],["one-arm-machine-row","单臂器械划船","back","","单边划船机"],["one-arm-high-row","单臂高位划船机","back","",""],["dumbbell-bent-row","双哑铃俯身划船","back","","俯身双臂哑铃划船"],["paused-deadlift","暂停硬拉","back","b","停顿硬拉"],["snatch-grip-deadlift","宽握硬拉","back","b","抓举握距硬拉"],["weighted-back-extensions","负重山羊挺身","back","","负重背伸"],["overhead-press","杠铃站姿推举","shoulders","b","站姿推举|推举|杠铃推举|军事推举"],["dumbbell-shoulder-press","哑铃推肩","shoulders","","坐姿哑铃推肩|坐姿哑铃推举|哑铃推举"],["arnold-press","阿诺德推举","shoulders","",""],["shoulder-press-machine","坐姿推肩机","shoulders","","器械推肩"],["smith-machine-overhead-press","史密斯推肩","shoulders","",""],["push-press","借力推举","shoulders","b",""],["landmine-press","地雷管推举","shoulders","b",""],["lateral-raises","哑铃侧平举","shoulders","","站姿哑铃侧平举|侧平举"],["cable-lateral-raise","绳索侧平举","shoulders","","龙门架侧平举|滑轮侧平举"],["machine-lateral-raise","器械侧平举","shoulders","",""],["front-raises","哑铃前平举","shoulders","","前平举"],["plate-front-raise","杠铃片前平举","shoulders","",""],["rear-delt-fly","俯身哑铃飞鸟","shoulders","","俯身飞鸟|哑铃反向飞鸟|哑铃后束飞鸟|反向飞鸟"],["reverse-pec-deck","反向蝴蝶机","shoulders","","蝴蝶机反向飞鸟|反向夹胸机|反向蝴蝶机飞鸟|器械反向飞鸟"],["face-pulls","绳索面拉","shoulders","","龙门架面拉|绳索拉脸|面拉"],["upright-row","杠铃直立划船","shoulders","b","直立划船"],["band-pull-apart","弹力带拉开","shoulders","",""],["pike-push-up","屈体俯卧撑","shoulders","",""],["handstand-push-up","倒立俯卧撑","shoulders","",""],["band-external-rotation","弹力带肩外旋","shoulders","",""],["cable-external-rotation","绳索肩外旋","shoulders","",""],["push-jerk","借力挺","shoulders","b",""],["single-arm-overhead-press","单臂哑铃推举","shoulders","",""],["dumbbell-push-press","哑铃借力推举","shoulders","",""],["dumbbell-scaption","哑铃 Y 字前举","shoulders","","肩胛面上举"],["dumbbell-upright-row","哑铃直立划船","shoulders","",""],["seated-barbell-press","坐姿杠铃推举","shoulders","b","坐姿推举"],["incline-y-raise","上斜俯卧 Y 字上举","shoulders","","Y 字上举"],["cable-upright-row","绳索直立划船","shoulders","",""],["cable-y-raise","绳索 Y 字上举","shoulders","",""],["cable-front-raise","绳索前平举","shoulders","",""],["cable-internal-rotation","绳索肩内旋","shoulders","",""],["wall-handstand-hold","靠墙倒立","shoulders","t","倒立支撑"],["band-internal-rotation","弹力带肩内旋","shoulders","","弹力带内旋"],["band-lateral-raise","弹力带侧平举","shoulders","",""],["band-overhead-press","弹力带推肩","shoulders","","弹力带推举"],["prone-t-raise","俯卧T字上举","shoulders","","俯卧T字飞鸟"],["prone-w-raise","俯卧W字上举","shoulders","",""],["prone-y-raise","俯卧Y字上举","shoulders","",""],["reverse-snow-angels","俯卧反向雪天使","shoulders","","反向天使"],["scap-push-ups","肩胛俯卧撑","shoulders","","肩胛前伸俯卧撑"],["cable-rear-delt-fly","绳索反向飞鸟","shoulders","","龙门架反向飞鸟|绳索后束飞鸟|交叉绳索反向飞鸟"],["single-arm-rear-delt-fly","单臂绳索反向飞鸟","shoulders","","单边绳索后束飞鸟"],["incline-rear-delt-fly","上斜俯卧反向飞鸟","shoulders","","胸托哑铃反向飞鸟"],["seated-rear-delt-fly","坐姿俯身飞鸟","shoulders","","坐姿反向飞鸟"],["rear-delt-row","哑铃后束划船","shoulders","","宽肘胸托划船"],["seated-lateral-raise","坐姿哑铃侧平举","shoulders","",""],["one-arm-lateral-raise","单臂哑铃侧平举","shoulders","",""],["lean-away-lateral-raise","外倾绳索侧平举","shoulders","","倾斜绳索侧平举"],["behind-body-lateral-raise","背后绳索侧平举","shoulders","","身后侧平举"],["double-cable-lateral-raise","双臂绳索侧平举","shoulders","","交叉绳索侧平举"],["barbell-front-raise","杠铃前平举","shoulders","b",""],["standing-db-shoulder-press","站姿哑铃推肩","shoulders","","站姿哑铃推举"],["neutral-shoulder-press","对握哑铃推肩","shoulders","",""],["one-arm-kettlebell-press","单臂壶铃推举","shoulders","","壶铃严格推"],["kneeling-face-pulls","跪姿绳索面拉","shoulders","","跪姿面拉"],["band-face-pulls","弹力带面拉","shoulders","",""],["barbell-curl","杠铃弯举","arms","b",""],["ez-bar-curl","曲杆弯举","arms","","EZ杆弯举"],["biceps-curl","哑铃弯举","arms","","站姿哑铃弯举|哑铃二头弯举"],["alternating-dumbbell-curl","交替哑铃弯举","arms","",""],["hammer-curls","锤式弯举","arms","","哑铃锤式弯举|锤弯"],["incline-dumbbell-curl","上斜哑铃弯举","arms","",""],["concentration-curl","集中弯举","arms","",""],["preacher-curl","牧师凳弯举","arms","",""],["machine-preacher-curl","器械弯举","arms","",""],["cable-curl","绳索弯举","arms","","龙门架弯举|绳索二头弯举"],["rope-hammer-curl","绳索锤式弯举","arms","",""],["reverse-curl","反握弯举","arms","",""],["tricep-pushdowns","绳索三头下压","arms","","三头下压|直杆下压|龙门架下压|绳索下压"],["skull-crushers","仰卧杠铃臂屈伸","arms","","仰卧臂屈伸"],["dumbbell-skull-crusher","仰卧哑铃臂屈伸","arms","",""],["overhead-triceps-extension","哑铃颈后臂屈伸","arms","","过头臂屈伸"],["cable-overhead-triceps-extension","绳索过头臂屈伸","arms","",""],["dumbbell-kickback","哑铃俯身臂屈伸","arms","","俯身臂屈伸"],["cable-triceps-kickback","绳索三头后踢","arms","",""],["bench-dip","凳上臂屈伸","arms","",""],["diamond-push-up","钻石俯卧撑","arms","",""],["close-grip-bench-press","窄距杠铃卧推","arms","b","窄距卧推"],["machine-triceps-extension","器械三头臂屈伸","arms","",""],["seated-dip-machine","坐姿臂屈伸机","arms","",""],["wrist-curl","杠铃腕弯举","arms","b","腕弯举"],["reverse-wrist-curl","反握腕弯举","arms","b",""],["seated-dumbbell-curl","坐姿哑铃弯举","arms","",""],["dumbbell-preacher-curl","哑铃牧师凳弯举","arms","",""],["zottman-curl","佐特曼弯举","arms","",""],["cross-body-hammer-curl","交叉锤式弯举","arms","",""],["spider-curl","蜘蛛弯举","arms","",""],["dumbbell-wrist-curl","哑铃腕弯举","arms","",""],["dumbbell-reverse-wrist-curl","哑铃反握腕弯举","arms","",""],["jm-press","JM 推","arms","b","JM推举"],["single-arm-cable-curl","单臂绳索弯举","arms","",""],["wrist-roller","腕力卷","arms","","卷腕|卷腕轴"],["plate-pinch-hold","捏杠铃片","arms","t","捏片|杠铃片捏握"],["backpack-biceps-curl","背包弯举","arms","",""],["band-bicep-curl","弹力带弯举","arms","",""],["band-tricep-pushdown","弹力带三头下压","arms","","弹力带下压"],["suspension-biceps-curl","悬挂带弯举","arms","","TRX弯举"],["suspension-triceps-extension","悬挂带臂屈伸","arms","","TRX臂屈伸"],["sphinx-push-up","斯芬克斯俯卧撑","arms","","前臂俯卧撑"],["towel-wring","拧毛巾","arms","","毛巾握力训练"],["single-arm-cable-pushdown","单臂绳索三头下压","arms","","单臂绳索下压|单手下压|单臂三头下压"],["reverse-cable-pushdown","反握绳索下压","arms","","反手三头下压"],["rope-triceps-pushdown","绳把三头下压","arms","","绳索分绳下压"],["single-arm-overhead-triceps-extension","单臂哑铃颈后臂屈伸","arms","","单臂过头臂屈伸"],["single-cable-overhead-triceps","单臂绳索过头臂屈伸","arms","",""],["incline-dumbbell-skull-crusher","上斜哑铃臂屈伸","arms","",""],["bayesian-curl","贝叶斯弯举","arms","","身后绳索弯举|贝叶斯绳索弯举"],["cable-reverse-curl","绳索反握弯举","arms","","绳索反向弯举"],["cable-preacher-curl","绳索牧师凳弯举","arms","","绳索斜托弯举"],["incline-hammer-curl","上斜锤式弯举","arms","","上斜锤弯"],["preacher-hammer-curl","牧师凳锤式弯举","arms","",""],["dumbbell-reverse-curl","哑铃反向弯举","arms","","哑铃反握弯举"],["wide-barbell-curl","宽握杠铃弯举","arms","b",""],["close-barbell-curl","窄握杠铃弯举","arms","b",""],["cable-wrist-curl","绳索腕弯举","arms","",""],["band-overhead-triceps-extension","弹力带过头臂屈伸","arms","",""],["squat","杠铃深蹲","legs","b","深蹲|后蹲"],["front-squat","杠铃前蹲","legs","b","前蹲"],["goblet-squat","高脚杯深蹲","legs","",""],["dumbbell-squat","哑铃深蹲","legs","",""],["bodyweight-squat","自重深蹲","legs","",""],["box-squat","坐凳深蹲","legs","","箱式深蹲"],["sumo-squat","相扑深蹲","legs","",""],["smith-machine-squat","史密斯深蹲","legs","","史密斯机深蹲"],["hack-squat","哈克深蹲","legs","","哈克蹲"],["leg-press","腿举","legs","","倒蹬|倒蹬机"],["bulgarian-split-squat","保加利亚分腿蹲","legs","","保加利亚蹲|保加利亚箭步蹲"],["dumbbell-lunge","哑铃箭步蹲","legs","","箭步蹲"],["barbell-lunge","杠铃箭步蹲","legs","b",""],["reverse-lunge","后撤步箭步蹲","legs","","反向箭步蹲"],["lateral-lunge","侧弓步","legs","",""],["step-ups","登阶","legs","",""],["dumbbell-step-up","哑铃登阶","legs","",""],["leg-extension","腿屈伸","legs","","坐姿腿屈伸|腿伸展|踢腿机"],["leg-curl","俯卧腿弯举","legs","","趴姿腿弯举|腿弯举"],["seated-leg-curl","坐姿腿弯举","legs","",""],["romanian-deadlift","罗马尼亚硬拉","legs","b","罗马尼亚拉|罗马硬拉|RDL"],["dumbbell-romanian-deadlift","哑铃罗马尼亚硬拉","legs","",""],["single-leg-romanian-deadlift","单腿罗马尼亚硬拉","legs","",""],["sumo-deadlift","相扑硬拉","legs","b",""],["trap-bar-deadlift","六角杠硬拉","legs","b",""],["good-morning","杠铃早安式","legs","b","早安式体前屈"],["nordic-hamstring-curl","北欧挺","legs","",""],["standing-calf-raise-machine","站姿提踵机","legs","","站姿提踵"],["seated-calf-raise-machine","坐姿提踵机","legs","","坐姿提踵"],["calf-raises","自重提踵","legs","",""],["pistol-squat","单腿深蹲","legs","",""],["wall-sit","靠墙静蹲","legs","t",""],["hip-adduction-machine","髋内收机","legs","","夹腿|坐姿夹腿|内收机|髋内收"],["barbell-split-squat","杠铃分腿蹲","legs","b",""],["barbell-reverse-lunge","杠铃后撤步箭步蹲","legs","b",""],["barbell-step-up","杠铃登阶","legs","b",""],["zercher-squat","泽奇深蹲","legs","b",""],["overhead-squat","过顶深蹲","legs","b",""],["landmine-squat","地雷管深蹲","legs","b",""],["landmine-romanian-deadlift","地雷管罗马尼亚硬拉","legs","b",""],["dumbbell-deadlift","哑铃硬拉","legs","",""],["dumbbell-reverse-lunge","哑铃后撤步箭步蹲","legs","",""],["dumbbell-calf-raise","哑铃提踵","legs","",""],["seated-calf-raise","哑铃坐姿提踵","legs","",""],["kettlebell-goblet-squat","壶铃高脚杯深蹲","legs","",""],["kettlebell-goblet-lunge","壶铃高脚杯箭步蹲","legs","",""],["kettlebell-deadlift","壶铃硬拉","legs","",""],["kettlebell-romanian-deadlift","壶铃罗马尼亚硬拉","legs","",""],["kettlebell-sumo-deadlift","壶铃相扑硬拉","legs","",""],["paused-squat","暂停深蹲","legs","b","停顿深蹲"],["belt-squat","腰带深蹲","legs","","腰带深蹲机"],["pendulum-squat","钟摆深蹲","legs","","钟摆深蹲机"],["v-squat","V 型深蹲","legs","","V深蹲|V 型深蹲机"],["seated-leg-press","坐姿腿举机","legs","","坐姿蹬腿"],["leg-press-moving-plate","踏板式腿举机","legs","","推板式腿举"],["single-leg-leg-press","单腿腿举","legs","",""],["standing-leg-curl-machine","站姿腿弯举机","legs","","站姿腿弯举"],["glute-ham-raise","臀腿抬升","legs","","GHR"],["leg-press-calf-raise","腿举机提踵","legs","","腿举提踵"],["smith-machine-calf-raise","史密斯提踵","legs","",""],["smith-machine-romanian-deadlift","史密斯罗马尼亚硬拉","legs","",""],["smith-machine-lunge","史密斯箭步蹲","legs","","史密斯分腿蹲"],["tibialis-raise-machine","胫骨前肌机","legs","","勾脚训练"],["sissy-squat","西西深蹲","legs","","西斯深蹲"],["reverse-nordic","反向北欧","legs","",""],["cossack-squat","哥萨克深蹲","legs","",""],["band-ankle-dorsiflexion","弹力带勾脚","legs","","弹力带踝背屈"],["band-deadlift","弹力带硬拉","legs","",""],["band-leg-extension","弹力带腿屈伸","legs","",""],["band-lying-leg-curl","弹力带俯卧腿弯举","legs","","弹力带腿弯举"],["band-squat","弹力带深蹲","legs","",""],["bodyweight-good-mornings","徒手早安式","legs","","自重早安式"],["curtsy-lunge","交叉后撤弓步蹲","legs","","屈膝礼弓步蹲"],["hamstring-walkout","臀桥脚跟走","legs","","腘绳肌走步"],["hindu-squat","印度深蹲","legs","","印度式深蹲"],["jump-lunge","弓步跳","legs","","交替箭步跳"],["lateral-step-up","侧向登阶","legs","","侧向上台阶"],["seated-knee-extension","坐姿徒手伸膝","legs","",""],["single-leg-calf-raise","单腿提踵","legs","","单脚提踵"],["sliding-hamstring-curl","滑动腿弯举","legs","","毛巾腿弯举"],["stability-ball-hamstring-curl","瑜伽球腿弯举","legs","","瑞士球腿弯举"],["stability-ball-wall-squat","瑜伽球靠墙深蹲","legs","","瑞士球深蹲"],["standing-hamstring-curl","站姿徒手腿弯举","legs","",""],["step-down","单腿下台阶","legs","","台阶下蹲"],["suspension-assisted-squat","悬挂带辅助深蹲","legs","","TRX深蹲"],["suspension-hamstring-curl","悬挂带腿弯举","legs","","TRX腿弯举"],["wall-tibialis-raise","靠墙勾脚","legs","","靠墙胫骨前肌提踵"],["high-bar-squat","高杠深蹲","legs","b","高杠后蹲"],["low-bar-squat","低杠深蹲","legs","b","低杠后蹲"],["heel-elevated-squat","垫脚深蹲","legs","b","脚跟垫高深蹲"],["smith-front-squat","史密斯前蹲","legs","","史密斯颈前深蹲"],["smith-bulgarian-split-squat","史密斯保加利亚分腿蹲","legs","","史密斯保加利亚蹲"],["barbell-bulgarian-split-squat","杠铃保加利亚分腿蹲","legs","b",""],["dumbbell-split-squat","哑铃原地分腿蹲","legs","","哑铃分腿蹲"],["walking-dumbbell-lunge","哑铃行走箭步蹲","legs","","负重弓步走"],["walking-bodyweight-lunge","行走箭步蹲","legs","","弓步走|行走弓步蹲"],["single-leg-extension","单腿腿屈伸","legs","","单腿伸膝机"],["single-lying-leg-curl","单腿俯卧腿弯举","legs","",""],["single-seated-leg-curl","单腿坐姿腿弯举","legs","",""],["high-foot-leg-press","高脚位腿举","legs","","高位腿举"],["wide-leg-press","宽距腿举","legs","","宽站距腿举"],["narrow-leg-press","窄距腿举","legs","","窄站距腿举"],["stiff-legged-barbell-deadlift","直腿硬拉","legs","b","杠铃直腿硬拉"],["kickstand-deadlift","错步罗马尼亚硬拉","legs","","错步硬拉|支撑腿硬拉|B站姿罗马尼亚硬拉"],["band-good-morning","弹力带早安式","legs","",""],["barbell-calf-raise","杠铃站姿提踵","legs","b","杠铃提踵"],["single-leg-seated-calf","单腿坐姿提踵","legs","",""],["cable-hip-adduction","绳索站姿髋内收","legs","","绳索内收腿"],["hip-thrusts","杠铃臀推","glutes","b","杠铃髋推|臀推"],["hip-thrust-machine","臀推机","glutes","",""],["smith-machine-hip-thrust","史密斯臀推","glutes","",""],["glute-bridge","臀桥","glutes","",""],["barbell-glute-bridge","杠铃臀桥","glutes","b",""],["single-leg-glute-bridge","单腿臀桥","glutes","",""],["cable-kickback","绳索后踢腿","glutes","","龙门架后踢腿"],["machine-glute-kickback","器械后踢腿","glutes","",""],["donkey-kicks","跪姿后踢腿","glutes","",""],["fire-hydrants","消防栓式","glutes","",""],["clamshells","蚌式开合","glutes","","蚌式|贝壳式"],["hip-abduction-machine","髋外展机","glutes","","坐姿髋外展|外展机|坐姿开腿|髋外展"],["standing-cable-hip-abduction","绳索站姿外展","glutes","","绳索髋外展"],["band-lateral-walk","弹力带侧向行走","glutes","",""],["cable-pull-through","绳索后拉","glutes","",""],["dumbbell-hip-thrust","哑铃臀推","glutes","",""],["reverse-hyperextension","反向背伸","glutes","","反向超伸"],["band-glute-kickback","弹力带后踢腿","glutes","",""],["banded-glute-bridge","弹力带臀桥","glutes","","迷你带臀桥"],["bodyweight-hip-thrust","自重臀推","glutes","","徒手臀推"],["frog-pumps","蛙式臀桥","glutes","","青蛙泵"],["glute-bridge-march","臀桥交替抬腿","glutes","","臀桥踏步"],["glute-squeeze","站姿臀肌等长收缩","glutes","t","站姿夹臀"],["side-lying-leg-raise","侧卧抬腿","glutes","","侧卧髋外展"],["standing-hip-abduction","站姿徒手髋外展","glutes","","站姿侧抬腿"],["single-leg-hip-thrust","单腿臀推","glutes","","单脚臀推"],["kickstand-hip-thrust","错步杠铃臀推","glutes","b","B站姿臀推"],["band-hip-abduction","弹力带站姿髋外展","glutes","","弹力带侧抬腿"],["band-clamshell","弹力带蚌式开合","glutes","","弹力带蚌式"],["weighted-glute-bridge","哑铃臀桥","glutes","",""],["quadruped-cable-kickback","跪姿绳索后踢腿","glutes","",""],["plank","平板支撑","core","t","肘撑平板"],["side-plank","侧平板支撑","core","t","侧桥"],["crunches","卷腹","core","",""],["sit-up","仰卧起坐","core","",""],["bicycle-crunch","交替卷腹","core","",""],["reverse-crunch","反向卷腹","core","",""],["leg-raises","仰卧抬腿","core","","仰卧举腿"],["hanging-leg-raise","悬垂举腿","core","",""],["hanging-knee-raise","悬垂屈膝举腿","core","",""],["captains-chair-knee-raise","罗马椅屈膝举腿","core","",""],["cable-crunch","跪姿绳索卷腹","core","","绳索卷腹"],["machine-abdominal-crunch","器械卷腹","core","",""],["ab-wheel-rollout","健腹轮","core","",""],["russian-twists","俄罗斯转体","core","",""],["mountain-climbers","登山跑","core","",""],["dead-bug","死虫式","core","","死虫"],["bird-dog","鸟狗式","core","",""],["v-up","V 字两头起","core","","V字两头起"],["flutter-kicks","交替踢腿","core","",""],["hollow-body-hold","空心支撑","core","t",""],["decline-sit-up","下斜仰卧起坐","core","",""],["cable-woodchopper","绳索伐木","core","",""],["pallof-press","帕洛夫推","core","",""],["dumbbell-side-bend","哑铃体侧屈","core","",""],["plank-shoulder-tap","平板支撑触肩","core","",""],["landmine-rotation","地雷管转体","core","b",""],["kettlebell-windmill","壶铃风车","core","",""],["barbell-rollout","杠铃健腹轮","core","b","杠铃滚轮"],["horizontal-cable-twist","绳索水平转体","core","",""],["standing-twister","站姿转体机","core","",""],["dragon-flag","龙旗","core","",""],["toes-to-bar","悬垂举腿触杠","core","","脚尖触杠|T2B"],["l-sit","L 字支撑","core","t","L坐|L字支撑"],["copenhagen-plank","哥本哈根侧桥","core","t","哥本哈根平板支撑"],["band-pallof-press","弹力带帕洛夫推","core","","弹力带抗旋转"],["bear-plank","熊式支撑","core","t","悬膝平板支撑"],["decline-crunch","下斜卷腹","core","",""],["heel-taps","仰卧交替摸脚跟","core","","左右摸踝"],["hollow-body-rock","空心摇摆","core","","船式摇摆"],["knee-plank","跪姿平板支撑","core","t",""],["knee-side-plank","跪姿侧平板支撑","core","t","屈膝侧桥"],["oblique-crunch","侧卧卷腹","core","","侧卷腹"],["plank-jack","平板开合跳","core","",""],["plank-up-down","平板交替撑起","core","","平板上下支撑"],["reverse-plank","反向平板支撑","core","t","仰卧直臂支撑"],["seated-knee-tuck","坐姿收膝","core","","坐姿收腹"],["side-plank-hip-dip","侧桥沉髋","core","","侧平板抬髋"],["side-plank-leg-raise","侧桥抬腿","core","","侧平板髋外展"],["stability-ball-crunch","瑜伽球卷腹","core","","瑞士球卷腹"],["stability-ball-knee-tuck","瑜伽球屈膝收腹","core","","瑞士球收膝"],["stability-ball-pike","瑜伽球屈体提髋","core","","瑞士球屈体"],["stability-ball-rollout","瑜伽球前滚","core","","瑜伽球健腹"],["standing-knee-drive","站姿交叉提膝","core","","站姿肘碰膝"],["toe-touches","仰卧直腿触趾","core","","仰卧触脚尖"],["windshield-wipers","仰卧雨刷式","core","","仰卧摆腿"],["weighted-plank","负重平板支撑","core","t",""],["long-lever-plank","长杠杆平板支撑","core","t","长臂平板支撑"],["weighted-crunch","负重卷腹","core","","抱片卷腹"],["burpees","波比跳","fullbody","",""],["kettlebell-swing","壶铃摇摆","fullbody","","壶铃摆荡"],["thruster","杠铃火箭推","fullbody","b",""],["dumbbell-thruster","哑铃火箭推","fullbody","",""],["power-clean","杠铃高翻","fullbody","b","高翻"],["medicine-ball-slam","药球砸地","fullbody","",""],["battle-rope-double-waves","战绳双手甩绳","fullbody","",""],["turkish-get-up","土耳其起立","fullbody","",""],["farmers-walk","农夫行走","fullbody","",""],["box-jump","跳箱","fullbody","",""],["jump-squat","深蹲跳","fullbody","",""],["jumping-jacks","开合跳","fullbody","",""],["high-knees","原地高抬腿","fullbody","",""],["jump-rope","跳绳","fullbody","",""],["hang-clean","悬垂高翻","fullbody","b",""],["snatch","杠铃抓举","fullbody","b","抓举"],["kettlebell-clean","壶铃高翻","fullbody","",""],["kettlebell-snatch","壶铃抓举","fullbody","",""],["suitcase-carry","手提箱行走","fullbody","",""],["overhead-carry","过顶行走","fullbody","",""],["dumbbell-front-rack-carry","哑铃前架行走","fullbody","",""],["bear-crawl","熊爬","fullbody","","熊式爬行"],["crab-walk","螃蟹爬","fullbody","","蟹行"],["broad-jump","立定跳远","fullbody","","水平跳远"],["inchworm","尺蠖爬行","fullbody","","毛毛虫爬"],["skater-jump","滑冰跳","fullbody","","滑雪侧跳"],["squat-thrust","立卧撑","fullbody","","无跳波比|深蹲后踢腿"],["tuck-jump","收腹跳","fullbody","","抱膝跳"],["kettlebell-front-rack-carry","双壶铃前架行走","fullbody","",""],["sled-push","推雪橇","fullbody","t","雪橇推|雪橇车推行"],["sled-drag","拉雪橇","fullbody","t","雪橇拖行|倒拉雪橇"]]/*FITLIB:END*/;
const CAT2GROUP={chest:'胸部',back:'背部',shoulders:'肩部',arms:'手臂',legs:'腿部',glutes:'臀部',core:'核心',fullbody:'全身'};
const GROUPS=['胸部','背部','肩部','手臂','腿部','臀部','核心','全身','其他'];
/* names 练迹 used to offer, kept so old logs and habits still work; the ones the library has an entry for by now are left out below */
const EXTRA_BY_GROUP={'背部':['负重引体向上','单臂高位下拉'],'肩部':['古巴推举'],'手臂':['直杆下压'],'腿部':['倒蹬','行走箭步蹲','直腿硬拉'],'全身':['挺举','壶铃挺举','推雪橇','拉雪橇','翻轮胎']};
const LIB_NAME={},LIB_ID={},LIB_ALIASES={};
FITLIB.forEach(([id,n,c,f,al])=>{LIB_NAME[id]=n;LIB_ID[n]=id;LIB_ALIASES[n]=al?al.split('|'):[];});
FITLIB.forEach(([id,n])=>LIB_ALIASES[n].forEach(a=>{if(!LIB_ID[a])LIB_ID[a]=id;}));
/* the library's name for anything it knows by another name (卧推 → 杠铃卧推); other names stay as they are */
const canonName=n=>{n=String(n||'').trim();const id=LIB_ID[n];return id?LIB_NAME[id]:n;};
const LIB_BY_GROUP=(()=>{const m={};GROUPS.filter(g=>g!=='其他').forEach(g=>m[g]=[]);FITLIB.forEach(([id,n,c])=>{if(CAT2GROUP[c])m[CAT2GROUP[c]].push(n);});Object.entries(EXTRA_BY_GROUP).forEach(([g,a])=>m[g].push(...a.filter(n=>!LIB_ID[n])));return m;})();
const LIB=Object.entries(LIB_BY_GROUP).flatMap(([g,arr])=>arr.map(n=>[n,g]));
const LIBMAP=(()=>{const m=Object.fromEntries(LIB);FITLIB.forEach(([id,n,c])=>{const g=CAT2GROUP[c];if(g)LIB_ALIASES[n].forEach(a=>{if(!m[a])m[a]=g;});});return m;})();
/* q (lower case) is in the name or in one of the names it is also known by */
const nameMatches=(n,q)=>n.toLowerCase().includes(q)||(LIB_ALIASES[n]||[]).some(a=>a.toLowerCase().includes(q));
const GROUP_KEYS=[['腿弯举','腿部'],['腿屈伸','腿部'],['提踵','腿部'],['反向飞鸟','肩部'],['飞鸟','胸部'],['夹胸','胸部'],['卧推','胸部'],['推胸','胸部'],['俯卧撑','胸部'],['臂屈伸','手臂'],['下压','手臂'],['弯举','手臂'],['推举','肩部'],['推肩','肩部'],['平举','肩部'],['面拉','肩部'],['耸肩','背部'],['硬拉','背部'],['引体','背部'],['下拉','背部'],['划船','背部'],['臀','臀部'],['蹲','腿部'],['腿举','腿部'],['弓步','腿部'],['卷腹','核心'],['支撑','核心'],['举腿','核心'],['腹','核心'],['高翻','全身'],['抓举','全身'],['挺举','全身'],['壶铃','全身']];
const guessGroup=n=>{n=String(n||'').trim();if(!n)return null;if(LIBMAP[n])return LIBMAP[n];const k=GROUP_KEYS.find(([kw])=>n.includes(kw));return k?k[1]:null;};
const MAIN=['杠铃深蹲','高杠深蹲','低杠深蹲','杠铃卧推','杠铃硬拉','杠铃站姿推举'];
const BARBELL=new Set([...FITLIB.filter(r=>r[3].includes('b')).map(r=>r[1]),'挺举']);
/* held for time, not reps */
const TIMED=FITLIB.filter(r=>r[3].includes('t')).map(r=>r[1]);
const BIG_LOWER=new Set(['深蹲','高杠深蹲','低杠深蹲','前蹲','箱式深蹲','暂停深蹲','哈克深蹲','史密斯深蹲','硬拉','赤字硬拉','暂停硬拉','宽握硬拉','相扑硬拉','六角杠硬拉','架上拉','罗马尼亚硬拉','直腿硬拉','泽奇深蹲','腿举','倒蹬','臀推'].map(canonName));
const CARDIO_LIST=[['跑步','户外跑'],['跑步机',''],['爬坡','跑步机坡度走 / 户外爬坡'],['快走',''],['徒步',''],['登山',''],['越野跑',''],['骑行','户外骑行'],['动感单车','室内单车'],
  ['游泳',''],['自由泳',''],['蛙泳',''],['仰泳',''],['蝶泳',''],['水中有氧',''],['划船机',''],['滑雪机',''],['椭圆机',''],['登山机','台阶机'],['爬楼梯',''],['跳绳',''],['战绳',''],
  ['HIIT','高强度间歇'],['Tabata',''],['有氧操',''],['原地踏步',''],['原地后踢跑',''],['搏击操',''],['拳击',''],['跳舞','含尊巴'],['篮球',''],['足球',''],['羽毛球',''],['乒乓球',''],['网球',''],['匹克球',''],['排球',''],['飞盘',''],
  ['攀岩',''],['滑雪',''],['滑冰',''],['轮滑',''],['瑜伽',''],['普拉提',''],['拉伸放松','']];
const CARDIO=CARDIO_LIST.map(x=>x[0]);
function fmtCardio(c,withType=true,ds=null){const p=[];if(+c.min>0)p.push(`${fmt(c.min)} 分钟`);if(+c.speed>0)p.push(`${fmt(c.speed,1)} km/h`);if(+c.km>0)p.push(`${fmt(c.km,2)} km`);if(+c.incline>0)p.push(`坡度 ${fmt(c.incline)}%`);if(+c.hr>0)p.push(`心率 ${Math.round(c.hr)}`);
  if(+c.kcal>0)p.push(`${Math.round(c.kcal)} 千卡`);else if(ds){const r=cardioKcal(c,weightOn(ds));if(r)p.push(`约 ${fmtInt(r5(r.gross))} 千卡`);}
  return ((withType?(c.type||'')+' ':'')+p.join(' · ')).trim();}

const validSets=e=>(e&&Array.isArray(e.sets)?e.sets:[]).filter(s=>+s.r>0);
const exGroup=e=>(e.group&&GROUPS.includes(e.group))?e.group:(guessGroup(e.name)||'其他');
const wVol=w=>(w.exercises||[]).reduce((a,e)=>a+validSets(e).reduce((b,s)=>b+(+s.w||0)*(+s.r||0),0),0);
const wSetN=w=>(w.exercises||[]).reduce((a,e)=>a+validSets(e).length,0);
const cardioMin=w=>(w.cardio||[]).reduce((a,c)=>a+(+c.min||0),0);
const e1rm=(w,r)=>{w=+w;r=+r;if(!(w>0)||!(r>0)||r>12)return 0;return r===1?w:w*(1+r/30);};
/* per-set RPE (optional): RIR = 10 − RPE; e1RM counts the reps left in reserve */
const setRpe=s=>{const v=+(s&&s.rpe);return v>=5&&v<=10?v:null;};
const setE1=s=>{const q=setRpe(s);return e1rm(s.w,(+s.r)+(q!=null?10-q:0));};
const isHard=s=>{const q=setRpe(s);return q==null||q>=7;};
/* one series per lift however it was logged: 卧推 / 平板卧推 / 杠铃卧推 all count as 杠铃卧推 */
const liftName=canonName;
const HINGE=['硬拉','早安','架上拉','山羊挺身','北欧挺'];
const isAdv=p=>/进阶|高水平/.test((p&&p.level)||'');
/* ---------- App (Android app) bridge: library ids <-> 练迹 names ---------- */
const FS_LABEL={EASY:'轻松',HARD:'吃力',PARTIAL:'没做完',FAILED:'失败'};
const FIT_RPE={HARD:9,PARTIAL:10,FAILED:10};
/* App library id -> name, and name (or another name for it) -> id: both from FITLIB */
const FIT2LJ=LIB_NAME;
const FIT_CARDIO={'treadmill-run':'跑步机','treadmill-incline-walk':'爬坡','elliptical':'椭圆机','stationary-bike':'动感单车','rowing-machine':'划船机','ski-machine':'滑雪机','stair-climber':'登山机','air-bike':'动感单车','jump-rope':'跳绳',
  'outdoor-run':'跑步','brisk-walk':'快走','outdoor-cycling':'骑行','lap-swimming':'游泳','freestyle-swim':'自由泳','breaststroke-swim':'蛙泳','hiking':'徒步','shadow-boxing':'拳击','step-jack':'有氧操','marching-in-place':'原地踏步','butt-kicks':'原地后踢跑'};
const LJ2FIT=LIB_ID;
const LJ2FIT_CARDIO=(()=>{const m={};Object.entries(FIT_CARDIO).forEach(([id,n])=>{if(!m[n])m[n]=id;});return m;})();

function fmtSets(sets){
  const ss=(sets||[]).filter(s=>+s.r>0);if(!ss.length)return '';
  const wv=s=>+s.w>0?fmt(s.w):'自重';
  const sameW=ss.every(s=>(+s.w||0)===(+ss[0].w||0));
  if(ss.some(s=>setRpe(s)!=null)){
    if(sameW&&ss.every(s=>+s.r===+ss[0].r))return `${wv(ss[0])}${+ss[0].w>0?' kg':''} · ${ss.length}×${ss[0].r} · RPE ${ss.map(s=>setRpe(s)!=null?fmt(setRpe(s)):'–').join('/')}`;
    return ss.map(s=>`${wv(s)}×${s.r}${setRpe(s)!=null?'@'+fmt(setRpe(s)):''}`).join(', ');
  }
  if(sameW&&ss.every(s=>+s.r===+ss[0].r))return `${wv(ss[0])}${+ss[0].w>0?' kg':''} · ${ss.length}×${ss[0].r}`;
  if(sameW)return `${wv(ss[0])}${+ss[0].w>0?' kg':''} · ${ss.map(s=>s.r).join('/')}`;
  return ss.map(s=>`${wv(s)}×${s.r}`).join(', ');
}

let _sw=null,_swSrc=null;
function W(){if(_swSrc!==src.workouts()){_swSrc=src.workouts();_sw=src.workouts().filter(w=>w&&typeof w.date==='string').slice().sort((a,b)=>a.date<b.date?1:a.date>b.date?-1:(b.createdAt||0)-(a.createdAt||0));}return _sw;}
function B(){return src.body().filter(b=>b&&typeof b.date==='string').slice().sort((a,b)=>a.date<b.date?-1:a.date>b.date?1:0);}
const exampleCount=()=>src.workouts().filter(w=>w.example).length+src.body().filter(b=>b.example).length;

/* ---------- analytics ---------- */
function sumVol(from,to){const t=todayStr();return W().reduce((a,w)=>{const g=daysBetween(w.date,t);return g>=from&&g<=to?a+wVol(w):a;},0);}
function groupSets(days){const t=todayStr(),g={};W().forEach(w=>{const a=daysBetween(w.date,t);if(a<0||a>=days)return;(w.exercises||[]).forEach(e=>{const k=exGroup(e);g[k]=(g[k]||0)+validSets(e).length;});});return g;}
function weekly(n){
  const thisMon=mondayOf(NOW()),arr=[];
  for(let i=n-1;i>=0;i--){const st=addDays(thisMon,-7*i);arr.push({start:st,key:ymd(st),vol:0,sessions:0,cardio:0,sets:{},current:i===0});}
  const idx=new Map(arr.map((w,i)=>[w.key,i]));
  W().forEach(w=>{const i=idx.get(ymd(mondayOf(pd(w.date))));if(i==null)return;const a=arr[i];a.vol+=wVol(w);a.sessions++;a.cardio+=cardioMin(w);(w.exercises||[]).forEach(e=>{const g=exGroup(e);a.sets[g]=(a.sets[g]||0)+validSets(e).length;});});
  return arr;
}
function liftData(){
  const t=todayStr(),map=new Map();
  W().forEach(w=>{const age=daysBetween(w.date,t);if(age<0||age>84)return;(w.exercises||[]).forEach(e=>{let best=0,bs=null,topW=0;validSets(e).forEach(s=>{const v=setE1(s);if(v>best){best=v;bs=s;}if(+s.w>topW)topW=+s.w;});const nm=liftName(e.name);if(best>0){if(!map.has(nm))map.set(nm,[]);map.get(nm).push({date:w.date,age,e1:best,set:bs,topW});}});});
  const arr=[...map.entries()].map(([name,ss])=>({name,ss:ss.slice().reverse()}));
  arr.sort((a,b)=>{const ma=MAIN.indexOf(a.name),mb=MAIN.indexOf(b.name);if(ma>=0||mb>=0)return (ma<0?99:ma)-(mb<0?99:mb);return b.ss.length-a.ss.length;});
  return arr;
}
function liftSummary(l){
  const recent=l.ss.filter(s=>s.age<=28),older=l.ss.filter(s=>s.age>28&&s.age<=56);
  const pool=recent.length?recent:l.ss.slice(-1);
  const cur=pool.reduce((a,s)=>s.e1>a.e1?s:a,pool[0]);
  const prev=older.length?Math.max(...older.map(s=>s.e1)):null;
  return {cur,prev,delta:prev!=null?cur.e1-prev:null,last:l.ss[l.ss.length-1]};
}
function weightSlope(pts){
  const x0=pts[0].d,xs=pts.map(p=>(p.d-x0)/864e5),ys=pts.map(p=>p.w),n=xs.length;
  const mx=xs.reduce((a,b)=>a+b,0)/n,my=ys.reduce((a,b)=>a+b,0)/n;let nu=0,de=0;
  for(let i=0;i<n;i++){nu+=(xs[i]-mx)*(ys[i]-my);de+=(xs[i]-mx)**2;}
  return de?nu/de*7:0;
}
function computeTips(){
  const T=[],ws=W(),t=todayStr(),p=P()||{},adv=isAdv(p);
  const inDays=(w,a0,a1)=>{const a=daysBetween(w.date,t);return a>=a0&&a<=a1;};
  if(!ws.length){T.push({lv:'info',t:'先记录第一次训练',d:'记下几次训练后，这里会根据你的数据提示训练量、恢复和进步情况。'});}
  else{
    const gap=daysBetween(ws[0].date,t);
    if(gap>=5)T.push({lv:'warn',t:`已经 ${gap} 天没练了`,d:'中断一周以上力量会开始回落。今天哪怕练 30 分钟全身也好，重量比上次轻 10% 左右。'});
    const mon=ymd(mondayOf(NOW())),n=ws.filter(w=>w.date>=mon&&w.date<=t).length,target=+p.days||3,left=7-((NOW().getDay()+6)%7);
    if(n>=target)T.push({lv:'good',t:`本周已完成 ${n} 次训练`,d:`达到每周 ${target} 次的目标。剩下几天把睡眠和蛋白质照顾好，让身体恢复。`});
    else if(target-n>left)T.push({lv:'warn',t:`本周还差 ${target-n} 次`,d:`这周只剩 ${left} 天（含今天），可以合并成一次全身训练，别硬塞导致恢复不足。`});
    const v7=sumVol(0,6),prev=[1,2,3,4].map(k=>sumVol(7*k,7*k+6)).filter(v=>v>0);
    if(prev.length>=2){const avg=prev.reduce((a,b)=>a+b,0)/prev.length,r=v7/avg;
      if(r>1.3)T.push({lv:'warn',t:`近 7 天训练量比之前高 ${Math.round((r-1)*100)}%`,d:'单周训练量增幅最好控制在 10–20%。如果关节酸痛或睡不好，下周先回到平均水平。'});
      else if(r<0.5&&gap<5)T.push({lv:'info',t:'近 7 天训练量明显偏低',d:'如果是计划内的减载周没问题；否则看看是不是每个动作的组数太少。'});}
    const g=groupSets(7),tot=Object.values(g).reduce((a,b)=>a+b,0);
    if(tot>=12){
      const miss=['胸部','背部','腿部'].filter(x=>!(g[x]>0));
      if(miss.length)T.push({lv:'warn',t:`最近 7 天没有练${miss.join('、')}`,d:'大肌群每周至少练 1–2 次，下次训练优先安排。'});
      if((g['胸部']||0)>=6&&(g['胸部']||0)>=1.6*(g['背部']||0))T.push({lv:'warn',t:'推多拉少',d:`胸部 ${g['胸部']} 组、背部 ${g['背部']||0} 组。长期推多拉少容易圆肩，加几组划船、引体或面拉。`});
      if(!adv){
        const over=Object.entries(g).filter(([k,v])=>k!=='其他'&&v>22).map(([k])=>k);
        if(over.length)T.push({lv:'info',t:`${over.join('、')}一周超过 22 组`,d:'每个肌群每周 10–20 组对大多数人足够，再多收益变小、恢复变差。'});
      }
    }
    if(adv){
      /* per-session ceiling instead of a weekly cap */
      let worst=null;
      ws.filter(w=>inDays(w,0,6)).forEach(w=>{const gs={};(w.exercises||[]).forEach(e=>{const k=exGroup(e);if(k==='核心'||k==='其他'||k==='全身')return;gs[k]=(gs[k]||0)+validSets(e).filter(isHard).length;});
        Object.entries(gs).forEach(([k,n])=>{if(n>12&&(!worst||n>worst.n))worst={k,n,w};});});
      if(worst)T.push({lv:'warn',t:`${md2(pd(worst.w.date))} 一次课练${worst.k} ${worst.n} 组`,d:'同一肌群一次课做到 10–12 个接近力竭的组以后，再加组带来的刺激很少，疲劳和恢复成本却照样涨，减脂期更明显。保留刺激最好的 2–3 个动作，多出来的组挪到这周另一次课，或者直接砍掉同类的重复动作。'});
      /* flat sets with no RPE: can't tell effective sets */
      const ex14=[];ws.filter(w=>inDays(w,0,13)).forEach(w=>(w.exercises||[]).forEach(e=>{const ss=validSets(e);if(ss.length>=3)ex14.push(ss);}));
      const flat=ex14.filter(ss=>ss.every(s=>setRpe(s)==null&&!s.fs)&&ss.every(s=>+s.w===+ss[0].w&&+s.r===+ss[0].r)).length;
      if(ex14.length>=6&&flat/ex14.length>=0.6)T.push({lv:'info',t:`${Math.round(flat/ex14.length*100)}% 的动作每组重量和次数都一样`,d:'而且没记 RPE，看不出每组离力竭还剩几次。如果第一组就留了 3 次以上，这些组大多不算有效组。每个动作至少给最后一组填 RPE（剩 2 次就填 8），页面和 AI 才能判断该加重量还是该减量。'});
      /* posterior chain */
      const w14=ws.filter(w=>inDays(w,0,13));
      if(w14.length>=5&&w14.some(w=>(w.exercises||[]).some(e=>exGroup(e)==='腿部'))){
        const names=w14.flatMap(w=>(w.exercises||[]).map(e=>e.name||''));
        if(!names.some(n=>HINGE.some(k=>n.includes(k))))T.push({lv:'warn',t:'近两周没有硬拉类动作',d:`后链（腘绳肌、臀、竖脊肌）只靠${names.some(n=>n.includes('腿弯举'))?'几组腿弯举':'臀桥之类的孤立动作'}。想保住整体力量，每周至少安排一次硬拉或罗马尼亚硬拉，减脂期 3–5 组、RPE 7–8 就够，和重深蹲隔开 48 小时以上。`});
      }
      /* running interference */
      let km=0;ws.filter(w=>inDays(w,0,6)).forEach(w=>(w.cardio||[]).forEach(c=>{if(RUN.has(c.type))km+=+c.km||((+c.min||0)/6);}));
      if(km>=15&&(g['腿部']||0)>0)T.push({lv:'info',t:`近 7 天跑了约 ${fmt(km,1)} km`,d:'跑步的冲击和离心负荷对下肢力量和肌肉的干扰，比单车和坡度走大得多。想保住深蹲，把一部分跑量换成单车或爬坡；跑步别排在重腿日前 24 小时内，同一天练就先力量后有氧，最好隔开几个小时。'});
    }
    const rp=ws.slice(0,3).map(w=>+w.rpe).filter(x=>x>0);
    if(rp.length===3&&rp.every(x=>x>=8.5))T.push({lv:'warn',t:'最近 3 次训练都很吃力',d:'RPE 连续 ≥ 8.5。高强度练了 4–6 周后安排一周减载（重量或组数减 40%），之后更容易继续进步。'});
    let pc=0;
    liftData().forEach(l=>{if(pc>=2)return;const sm=liftSummary(l);if(sm.delta==null)return;const n21=l.ss.filter(s=>s.age<=21).length;
      const cut=adv&&p.goal==='减脂',pctD=sm.prev?sm.delta/sm.prev*100:0;
      if(cut&&pctD<=-5&&n21>=2){T.push({lv:'warn',t:`${l.name}预估 1RM 掉了 ${fmt(-pctD,1)}%`,d:`近 4 周最好 ${fmt(sm.cur.e1)} kg，4–8 周前 ${fmt(sm.prev)} kg。减脂期掉超过 5% 通常是恢复或能量跟不上：先把训练日碳水加上去、砍掉辅助动作的低效组，主项保留 85% 以上的顶组；还在掉就把热量缺口收小。`});pc++;}
      else if(sm.delta>=2.5){T.push({lv:'good',t:`${l.name}预估 1RM 涨了 ${fmt(sm.delta)} kg`,d:`近 4 周最好的一组是 ${fmt(sm.cur.set.w)} kg × ${sm.cur.set.r}，保持现在的节奏。`});pc++;}
      else if(cut&&n21>=2){T.push({lv:'good',t:`减脂期${l.name}力量保住了`,d:`预估 1RM ${fmt(sm.cur.e1)} kg，和 4–8 周前的 ${fmt(sm.prev)} kg 基本持平。减脂期这就是目标：主项继续保持高强度，容量可以再低一点。`});pc++;}
      else if(sm.delta<=0&&n21>=2){T.push({lv:'info',t:`${l.name}最近没有进步`,d:'可以换个次数区间（比如 5 次组换成 8 次组）、多加一组，或者检查睡眠和热量够不够。'});pc++;}});
  }
  const bs=B().filter(b=>+b.weight>0&&daysBetween(b.date,t)<=28).map(b=>({d:pd(b.date),w:+b.weight}));
  if(bs.length>=4&&(bs[bs.length-1].d-bs[0].d)/864e5>=10){
    const sl=weightSlope(bs),pct=sl/bs[bs.length-1].w*100,goal=p.goal||'';
    const s=`近 4 周平均每周 ${sign(sl,2)} kg（${sign(pct,1)}%）。`;
    if(goal==='减脂'){
      if(pct>0.1)T.push({lv:'warn',t:'减脂期体重在上升',d:s+'每天少吃 200–300 千卡，或多走 3000–5000 步。'});
      else if(pct<-1.2)T.push({lv:'warn',t:'体重掉得有点快',d:s+'太快容易掉肌肉，适当多吃点碳水，蛋白质保持每公斤体重 1.6–2.2 g。'});
      else if(pct<=-0.3)T.push({lv:'good',t:'减脂节奏合适',d:s+'在推荐的每周 0.5–1% 附近。'});
      else T.push({lv:'info',t:'体重基本持平',d:s+'想继续减脂，可以每天少吃 200–300 千卡。'});
    }else if(goal==='增肌'){
      if(pct>0.6)T.push({lv:'warn',t:'增重偏快',d:s+'每周超过体重的 0.5%，多出来的大多是脂肪，热量可以少一点。'});
      else if(pct>=0.1)T.push({lv:'good',t:'增肌节奏合适',d:s+'继续保持热量和蛋白质。'});
      else T.push({lv:'info',t:'增肌期体重没涨',d:s+'每周涨 0.25–0.5% 比较理想，每天多吃 200–300 千卡试试。'});
    }else T.push({lv:'info',t:`体重每周 ${sign(sl,2)} kg`,d:'在「我的」里设置训练目标后，会判断这个速度合不合适。'});
  }else if(ws.length&&!src.body().some(b=>+b.weight>0))T.push({lv:'info',t:'还没有记录体重',d:'在「记录 → 身体数据」里每周称几次，就能看到体重趋势。'});
  else if(bs.length&&(p.goal==='减脂'||p.goal==='增肌'))T.push({lv:'info',t:`近 4 周只有 ${bs.length} 次体重记录`,d:adv?'公式估算在你这种训练量下误差可能有 ±400–500 千卡，判断真实缺口要看体重趋势。每天早上空腹称一次、看 7 天平均；连续记 2–3 周后，页面会用饮食和体重反推出你的真实消耗。':'每天或隔天早上空腹称一次，2 周后就能看出体重趋势，判断吃得合不合适。'});
  const dDays=[];for(let i=1;i<=7;i++){const ds=ymd(addDays(NOW(),-i)),s=dayIntake(ds);if(s.kcal>=500)dDays.push({ds,s});}
  if(dDays.length>=3){
    const kgR=B().filter(b=>+b.weight>0).pop(),avgP=dDays.reduce((a,x)=>a+x.s.p,0)/dDays.length,avgIn=dDays.reduce((a,x)=>a+x.s.kcal,0)/dDays.length;
    if(adv&&kgR){
      const avgC=dDays.reduce((a,x)=>a+x.s.c,0)/dDays.length,avgF=dDays.reduce((a,x)=>a+x.s.f,0)/dDays.length,kg=+kgR.weight;
      const n7=ws.filter(w=>inDays(w,1,7)&&wSetN(w)>0).length,cpk=avgC/kg,fpct=avgIn>0?avgF*9/avgIn*100:0;
      if(n7>=4&&cpk<3)T.push({lv:'warn',t:`碳水只有每公斤 ${fmt(cpk,1)} g`,d:`最近 ${dDays.length} 天平均碳水 ${Math.round(avgC)} g、脂肪 ${Math.round(avgF)} g（占热量 ${Math.round(fpct)}%），而这 7 天练了 ${n7} 次力量。大重量和高容量训练主要靠糖原供能，碳水太低时顶组和后半段的组质量会先掉。热量不变也能调：脂肪降到每公斤 0.7–0.8 g（约 ${Math.round(kg*0.75)} g），省下的热量换成碳水，集中放在训练前 2–3 小时和训练后。`});
      const bp=dDays.map(x=>dayItems(x.ds).filter(it=>it.meal==='早餐')).filter(a=>a.length).map(a=>sumItems(a).p);
      if(bp.length>=3){const avgB=bp.reduce((a,b)=>a+b,0)/bp.length,per=Math.round(kg*0.4);
        if(avgB<per*0.7)T.push({lv:'info',t:`早餐蛋白质平均只有 ${Math.round(avgB)} g`,d:`全天总量够，但分配不均。每餐约每公斤 0.4 g（你大约 ${per} g）、一天 4 餐，比集中在两顿大餐更有利于全天的肌肉蛋白合成。早餐加 3 个鸡蛋，或者一份希腊酸奶加一勺蛋白粉。`});}
    }
    if(kgR&&avgP>0&&avgP<1.4*kgR.weight)T.push({lv:'warn',t:'蛋白质吃得偏少',d:`最近 ${dDays.length} 天平均每天 ${Math.round(avgP)} g，约每公斤体重 ${fmt(avgP/kgR.weight,1)} g。训练的人建议 1.6–2.2 g，每餐加一份蛋、肉、鱼、豆腐或奶就够了。`});
    const es=dDays.map(x=>dayEnergy(x.ds)).filter(e=>!e.missing.length);
    if(es.length){const fo=es.reduce((a,e)=>a+e.total,0)/es.length,ad=adaptiveTDEE(),avgOut=ad&&Math.abs(ad.tdee-fo)/fo<=0.3?ad.tdee:fo;
      if(p.goal==='减脂'&&avgIn>avgOut-150)T.push({lv:'warn',t:'减脂期热量缺口不够',d:`最近平均每天吃 ${fmtInt(r10(avgIn))} 千卡，消耗估算约 ${fmtInt(r10(avgOut))}。每天再少吃 300 千卡左右，比如减半碗米饭、换掉含糖饮料。`});
      else if(p.goal==='增肌'&&avgIn<avgOut)T.push({lv:'warn',t:'增肌期吃得不够',d:`最近平均每天吃 ${fmtInt(r10(avgIn))} 千卡，比消耗估算 ${fmtInt(r10(avgOut))} 还少，肌肉很难长起来。每天加 300 千卡左右，比如一杯牛奶加一根香蕉。`});}
  }
  if(!p.goal)T.push({lv:'info',t:'完善个人资料',d:'填写目标、经验和每周训练天数后，提示和 AI 建议会更有针对性。',href:'#me'});
  const order={bad:0,warn:1,good:2,info:3};
  return T.sort((a,b)=>order[a.lv]-order[b.lv]).slice(0,adv?8:6);
}

/* ---------- daily energy estimate ---------- */
const ACT={'久坐':1.2,'轻度活动':1.35,'中度活动':1.5,'重体力':1.7};
const MET={'跑步':9,'跑步机':9,'越野跑':10,'快走':4.3,'徒步':6,'登山':7,'爬坡':8,'骑行':7.5,'动感单车':8.5,'游泳':6,'自由泳':7,'蛙泳':5.5,'仰泳':5,'蝶泳':11,'水中有氧':5.5,
  '划船机':7,'滑雪机':6.8,'椭圆机':5,'登山机':9,'爬楼梯':8,'跳绳':11,'战绳':8,'HIIT':8,'Tabata':9,'有氧操':6.5,'原地踏步':4.3,'原地后踢跑':8,'搏击操':7.5,'拳击':7.8,'跳舞':6,'篮球':6.5,'足球':7,'羽毛球':5.5,
  '乒乓球':4,'网球':7,'匹克球':4.5,'排球':4,'飞盘':5,'攀岩':7.5,'滑雪':7,'滑冰':7,'轮滑':7.5,'瑜伽':3,'普拉提':3,'拉伸放松':2.5};
const WALK=new Set(['快走','徒步','登山','爬坡']),RUN=new Set(['跑步','跑步机','越野跑']);
const r10=x=>Math.round(x/10)*10;
function cardioMET(c){
  const t=(c.type||'').trim(),min=+c.min||0,km=+c.km||0;
  let g=(+c.incline||0)/100;const v=cardioSpeed(c); // v: m/min
  if(RUN.has(t)){if(!v)return MET[t];return (0.2*v+0.9*v*g+3.5)/3.5;}           // ACSM running
  if(WALK.has(t)){
    if(!v&&!g&&t!=='快走'&&t!=='爬坡')return MET[t];
    if(t==='爬坡'&&!g)g=0.1;
    const vv=v||(t==='快走'?100:80);
    return vv>134?(0.2*vv+0.9*vv*g+3.5)/3.5:(0.1*vv+1.8*vv*g+3.5)/3.5;               // ACSM walking
  }
  if(t==='骑行'&&v){const kmh=v*0.06;return kmh<16?4:kmh<19?6.8:kmh<22?8:kmh<25?10:12;}
  if(MET[t])return MET[t];
  if(/泳/.test(t))return 6;if(/跑/.test(t))return 9;if(/走|步/.test(t))return 4.3;if(/骑|单车/.test(t))return 7;if(/球/.test(t))return 6;
  return 5;
}
const r5=x=>Math.round(x/5)*5;
/* speed in m/min: from distance and time, else from the treadmill speed (km/h) */
function cardioSpeed(c){const min=+c.min||0,km=+c.km||0,sp=+c.speed||0;if(min>0&&km>0)return km*1000/min;if(sp>0)return sp*1000/60;return null;}
function weightOn(ds){const bs=B().filter(b=>+b.weight>0);const r=bs.filter(b=>b.date<=ds).pop()||bs[0];return r?+r.weight:null;}
/* kcal for one cardio item. gross = whole time on the machine (what a watch shows); net = minus the resting kcal of those minutes, which the daily total already counts */
function cardioKcal(c,kg){
  if(!(kg>0))return null;
  const t=(c.type||'').trim(),km=+c.km||0,sp=+c.speed||0;let min=+c.min||0,assumed=false;
  if(!(min>0)&&km>0&&sp>0)min=km/sp*60;
  if(!(min>0)&&km>0&&RUN.has(t)){min=km*6;assumed=true;}
  if(!(min>0))return null;
  const rest=kg*min/60;
  if(+c.kcal>0)return {gross:+c.kcal,net:Math.max(0,+c.kcal-rest),min,method:'按你填的数值',own:true};
  const p=P()||{},hr=+c.hr||0;
  if(hr>=90&&hr<=210&&!RUN.has(t)&&!WALK.has(t)&&+p.age>0&&(p.sex==='男'||p.sex==='女')){
    const a=+p.age,k=p.sex==='男'?(-55.0969+0.6309*hr+0.1988*kg+0.2017*a)/4.184:(-20.4022+0.4472*hr-0.1263*kg+0.074*a)/4.184;
    if(k>0){const g=k*min;return {gross:g,net:Math.max(0,g-rest),min,method:`按平均心率 ${Math.round(hr)}（Keytel 公式）`};}
  }
  const cc={...c,min},met=cardioMET(cc),v=cardioSpeed(cc),g=met*kg*min/60;
  const walkACSM=WALK.has(t)&&(v||+c.incline>0||t==='爬坡'||t==='快走');
  const how=RUN.has(t)&&v?`ACSM 跑步公式，速度 ${fmt(v*0.06,1)} km/h`:walkACSM?`ACSM 步行公式，${v?`速度 ${fmt(v*0.06,1)} km/h`:`没填速度按 ${t==='快走'?6:4.8} km/h 估`}，${+c.incline>0?`坡度 ${fmt(c.incline)}%`:t==='爬坡'?'没填坡度按 10% 估':'平地'}`:`MET ${fmt(met,1)}`;
  return {gross:g,net:Math.max(0,g-rest),min,method:how+(assumed?'；没填时长，按每公里 6 分钟估':''),assumed};
}
function workoutEnergy(w,kg){
  let kcal=0,cmin=0;const parts=[];
  (w.cardio||[]).forEach(c=>{const r=cardioKcal(c,kg);if(!r)return;cmin+=r.min;
    kcal+=r.net;parts.push({name:c.type||'有氧',min:r.min,kcal:r.net,own:!!r.own});});
  const sets=wSetN(w);
  if(sets>0){let min=(+w.duration||0)-cmin;if(!(min>0))min=Math.max(15,sets*2.5);
    const rpe=+w.rpe||7,met=rpe>=9?6:rpe>=8?5:rpe>=7?4.5:3.5,k=(met-1)*kg*min/60;
    kcal+=k;parts.push({name:'力量训练',min,kcal:k});}
  return {kcal,parts};
}
// 一条有氧里手机大约计了多少步：跑步每分钟 160，走路 110，椭圆机 120，登山机和爬楼梯 80；单车、游泳这些不计步
function cardioSteps(c){const t=(c.type||'').trim(),m=+c.min||0;
  return m*(RUN.has(t)?160:WALK.has(t)?110:t==='椭圆机'?120:t==='登山机'||t==='爬楼梯'?80:0);}
function dayEnergy(ds){
  const p=P()||{},bs=B(),missing=[];
  const wRec=bs.filter(b=>+b.weight>0&&b.date<=ds).pop()||bs.find(b=>+b.weight>0);
  if(!wRec)missing.push('体重');
  const fRec=bs.filter(b=>+b.bodyFat>0&&b.date<=ds&&daysBetween(b.date,ds)<=60).pop();
  if(!fRec){if(!(+p.age>0))missing.push('年龄');if(!(+p.height>0))missing.push('身高');}
  if(missing.length)return {missing};
  const kg=+wRec.weight;let bmr,method;
  if(fRec){bmr=370+21.6*kg*(1-fRec.bodyFat/100);method=`Katch-McArdle 公式，体脂 ${fmt(fRec.bodyFat)}%`;}
  else{const s=p.sex==='男'?5:p.sex==='女'?-161:-78;bmr=10*kg+6.25*p.height-5*p.age+s;method=`Mifflin-St Jeor 公式${p.sex?'':'，未填性别取男女平均'}`;}
  const ws=W().filter(w=>w.date===ds),ex={kcal:0,parts:[]};
  ws.forEach(w=>{const r=workoutEnergy(w,kg);ex.kcal+=r.kcal;ex.parts.push(...r.parts);});
  const st=bs.find(b=>b.date===ds&&+b.steps>0);let neat,neatNote;
  if(st){let steps=+st.steps;
    // 当天步数里含有氧时走的步，这些已算进有氧消耗，扣掉免得重复算：日常活动和有氧分开
    ws.forEach(w=>(w.cardio||[]).forEach(c=>{steps-=cardioSteps(c);}));
    neat=bmr*0.2+Math.max(0,steps-3000)*kg*0.0005;neatNote=`按当天 ${fmtInt(st.steps)} 步`;}
  else{const a=ACT[p.activity]?p.activity:'久坐';neat=bmr*(ACT[a]-1);neatNote=`按「${a}」${p.activity?'':'（默认）'}`;}
  return {kg,bmr,neat,ex,total:bmr+neat+ex.kcal,method,neatNote,missing:[]};
}
function energyWeek(){return Array.from({length:7},(_,i)=>{const ds=ymd(addDays(NOW(),i-6));return {ds,E:dayEnergy(ds)};});}
function intakeTarget(avg,bmr,goal){
  const f={'减脂':[0.8,0.87],'增肌':[1.05,1.1],'提升力量':[1,1.05],'塑形':[0.88,0.95]}[goal]||[0.95,1.03];
  let lo=avg*f[0],hi=avg*f[1],clamped=false;
  if(lo<bmr){lo=bmr;clamped=true;}if(hi<lo+100)hi=lo+100;
  return {lo,hi,clamped,wk:(avg-(lo+hi)/2)*7/7700};
}
function intakeAdvice(avg,bmr,kg,goal){
  const {lo,hi,clamped,wk}=intakeTarget(avg,bmr,goal);
  return `${goal?`按「${goal}」目标`:'还没设置训练目标，按维持体重算'}，建议每天吃 <b>${fmtInt(r10(lo))}–${fmtInt(r10(hi))} 千卡</b>，蛋白质 <b>${Math.round(kg*1.6)}–${Math.round(kg*2.2)} 克</b>。`
    +(Math.abs(wk)>=0.05?`这样吃体重大约每周${wk>0?'下降':'上升'} ${fmt(Math.abs(wk),1)} kg。`:'这样吃体重应该基本不变。')
    +(clamped?'长期吃得比基础代谢还少不利于保留肌肉，所以下限按基础代谢算。':'')
    +'两三周后对照体重趋势再微调。';
}
/* ---------- diet ---------- */
const MEALS=['早餐','午餐','晚餐','加餐'];
// name, serving, kcal, protein g, carbs g, fat g (typical values, per serving)
const FOODS=[['米饭','1 碗（约 150 g 熟）',174,3.9,38.9,0.5],['杂粮饭','1 碗（约 150 g 熟）',165,4.5,34,1.2],['馒头','1 个（约 100 g）',223,7,47,1.1],['肉包子','1 个（约 100 g）',230,8.5,31,8],
  ['面条','1 碗（约 200 g 熟）',220,7.2,45,0.8],['全麦面包','1 片（约 35 g）',87,4.3,14.5,1.2],['燕麦片','40 g（干）',150,5.3,26.5,2.8],['红薯','1 个（约 200 g）',172,3.2,40,0.2],
  ['玉米','1 根',120,4,24,1.5],['土豆','1 个（约 200 g）',154,4,35,0.2],['水煮蛋','1 个',72,6.3,0.4,4.8],['蛋清','1 个',17,3.6,0.2,0],['鸡胸肉','100 g（熟）',165,31,0,3.6],
  ['瘦牛肉','100 g（熟）',190,26,0,9],['猪里脊','100 g（熟）',190,27,0,8.5],['三文鱼','100 g',208,20,0,13],['虾仁','100 g（熟）',99,24,0.2,0.3],['豆腐','100 g',98,9.5,3,5],
  ['牛奶','1 盒（250 ml）',163,8,12,9],['脱脂牛奶','1 盒（250 ml）',85,8.5,12.5,0.3],['无糖酸奶','1 杯（150 g）',100,5,8,5],['希腊酸奶','1 杯（150 g）',146,13.5,6,7.5],
  ['无糖豆浆','1 杯（300 ml）',93,9,3.6,4.8],['蛋白粉','1 勺（30 g）',120,24,3,1.5],['蛋白棒','1 根（60 g）',220,20,22,7],['香蕉','1 根',108,1.3,27,0.4],['苹果','1 个（约 200 g）',104,0.5,27,0.3],
  ['橙子','1 个（约 200 g）',94,1.8,23,0.2],['蓝莓','100 g',57,0.7,14,0.3],['西兰花','200 g（水煮）',68,5.6,13,0.8],['炒青菜','1 盘（约 200 g）',110,3,8,7.5],['番茄炒蛋','1 份（约 200 g）',230,11,10,17],
  ['宫保鸡丁','1 份（约 200 g）',380,26,16,24],['坚果','1 小把（25 g）',150,5,5,13],['牛油果','半个',112,1.4,6,10.3],['食用油','1 汤匙（10 g）',88,0,0,10],['饺子','10 个（猪肉白菜）',450,18,55,17],
  ['牛肉面','1 大碗',550,25,80,14],['炒饭','1 盘',650,18,90,24],['牛肉汉堡','1 个',520,25,45,27],['美式咖啡','1 杯',5,0.3,0,0],['拿铁','1 杯（350 ml）',150,8,12,7],['可乐','1 罐（330 ml）',139,0,35,0],['啤酒','1 罐（330 ml）',142,1.5,12,0]];
const r1=v=>v==null||!Number.isFinite(+v)?0:Math.max(0,Math.round(v*10)/10);
const rid=()=>Math.random().toString(36).slice(2,10)+Date.now().toString(36).slice(-4);
function dayItems(ds){const m=src.meals().find(x=>x.date===ds);return m&&Array.isArray(m.items)?m.items:[];}
function sumItems(items){return items.reduce((a,it)=>{const q=+it.qty||1;a.kcal+=(+it.kcal||0)*q;a.p+=(+it.p||0)*q;a.c+=(+it.c||0)*q;a.f+=(+it.f||0)*q;return a;},{kcal:0,p:0,c:0,f:0});}
const dayIntake=ds=>sumItems(dayItems(ds));
// What was burnt a day, worked back from the 3 weeks of meals and weigh-ins before day D.
function workedBack(D){
  const t=ymd(D),kc=[];
  for(let i=1;i<=21;i++){const s=dayIntake(ymd(addDays(D,-i)));if(s.kcal>=800)kc.push(s.kcal);}
  if(kc.length<10)return null;
  const pts=B().filter(b=>+b.weight>0&&daysBetween(b.date,t)>=1&&daysBetween(b.date,t)<=21).map(b=>({d:pd(b.date),w:+b.weight}));
  if(pts.length<4||(pts[pts.length-1].d-pts[0].d)/864e5<10)return null;
  const wk=weightSlope(pts),avg=kc.reduce((a,b)=>a+b,0)/kc.length;
  // A reading is easily 0.6 kg off the trend; with these weigh-ins that leaves the figure about this far off.
  const xs=pts.map(p=>(p.d-pts[0].d)/864e5),mx=xs.reduce((a,b)=>a+b,0)/xs.length,off=0.6*7700/Math.sqrt(xs.reduce((a,x)=>a+(x-mx)**2,0));
  return {tdee:avg-wk/7*7700,avgIn:avg,n:kc.length,slopeWk:wk,off};
}
// The figure the advice uses: worked back and formula (some 350 kcal off itself) in proportion to how sure each is, and
// of that the mean of the last 7 days. One weigh-in used to move the advice by 200 kcal overnight.
function adaptiveTDEE(){
  const ad=workedBack(NOW());if(!ad)return null;
  const E=Array.from({length:13},(_,i)=>dayEnergy(ymd(addDays(NOW(),-i)))),v=[];
  for(let i=0;i<7;i++){
    const wk=E.slice(i,i+7).filter(e=>!e.missing.length);if(!wk.length)continue;
    const f=wk.reduce((a,e)=>a+e.total,0)/wk.length,b=i?workedBack(addDays(NOW(),-i)):ad,ok=b&&Math.abs(b.tdee-f)/f<=0.3;
    if(!i&&!ok)break; // too far from the formula to be right: returned as it is, and left out by whoever asked
    const g=ok?350**2/(350**2+b.off**2):0;
    v.push(ok?g*b.tdee+(1-g)*f:f);
  }
  return {tdee:v.length?v.reduce((a,b)=>a+b,0)/v.length:ad.tdee,avgIn:ad.avgIn,n:ad.n,slopeWk:ad.slopeWk};
}
function tdeeBase(){
  const wk=energyWeek().filter(x=>!x.E.missing.length);if(!wk.length)return null;
  const avg=wk.reduce((a,x)=>a+x.E.total,0)/wk.length,last=wk[wk.length-1].E,ad=adaptiveTDEE(),use=ad&&Math.abs(ad.tdee-avg)/avg<=0.3;
  return {avg:use?ad.tdee:avg,formula:avg,ad:use?ad:null,bmr:last.bmr,kg:last.kg};
}
function foodPrompt(text,hasImg){
  return `你是营养师助手。估算用户吃的食物的热量和三大营养素${hasImg?'（结合图片，根据餐具和食物体积判断份量）':''}。
今天是 ${todayStr()}（${WD[NOW().getDay()]}）。
只回复一个 JSON 对象，不要其他文字。格式示例：
{"items":[{"name":"牛肉面","unit":"1 大碗（约 600 g）","kcal":550,"p":25,"c":80,"f":14,"meal":"午餐"},{"name":"卤蛋","unit":"1 个","kcal":80,"p":7,"c":1,"f":5,"meal":"午餐"}],"meal":"午餐","date":null,"note":""}
规则：
- 每种食物或饮料单独一项。kcal 是这一份的总热量（千卡），p、c、f 分别是这一份的蛋白质、碳水、脂肪克数。
- 份量没说清时，按中国常见的一人份估计，并在 unit 里写明你的假设，例如“1 碗，约 150 g 熟米饭”。
- 炒菜和外卖要把烹饪用油、酱料算进去；饮料、酒、零食也要算。
- 每一项都写 meal，只能是 早餐、午餐、晚餐、加餐（夜宵、下午茶算加餐）。用户一次说了好几餐（例如“早餐……午餐……晚餐……”）时，把每项分到它所在的那一餐；描述里完全没提餐次就写 null。
- 外层的 meal：所有食物都属于同一餐时写这一餐，否则写 null。
- name 只写食物本身，不要把“早餐”“午餐”之类的餐次写进 name。
- date：用户说了“昨天”之类才换算成具体日期，否则写 null。
- note：份量或做法很不确定时，用一句话说明；否则留空。
用户描述：
"""
${text||'（只有图片）'}
"""`;
}
const MEAL_ALIAS={'早饭':'早餐','午饭':'午餐','中饭':'午餐','晚饭':'晚餐','夜宵':'加餐','宵夜':'加餐','下午茶':'加餐'};
const normMeal=m=>{m=String(m||'').trim();m=MEAL_ALIAS[m]||m;return MEALS.includes(m)?m:null;};
const MEAL_IN_NAME=/^\s*(早餐|早饭|午餐|午饭|中饭|晚餐|晚饭|加餐|夜宵|宵夜|下午茶)\s*[：:]\s*|\s*[（(](早餐|早饭|午餐|午饭|中饭|晚餐|晚饭|加餐|夜宵|宵夜|下午茶)[）)]\s*$/;
function splitMealName(name){name=String(name||'').trim();const m=name.match(MEAL_IN_NAME);return m?{name:name.replace(MEAL_IN_NAME,'').trim()||name,meal:normMeal(m[1]||m[2])}:{name,meal:null};}
const normFood=x=>{const sp=splitMealName(x&&x.name);return {name:sp.name.slice(0,40),unit:String(x&&x.unit||'').trim().slice(0,40),kcal:Math.max(0,Math.round(num(x&&x.kcal)||0)),p:r1(num(x&&x.p)),c:r1(num(x&&x.c)),f:r1(num(x&&x.f)),meal:normMeal(x&&x.meal)||sp.meal};};
function frequentFoods(){
  const m=new Map();
  src.meals().forEach(d=>(d.items||[]).forEach(it=>{if(!it.name)return;const k=it.name+'|'+(it.unit||''),e=m.get(k);if(e)e.n++;else m.set(k,{name:it.name,unit:it.unit||'',kcal:+it.kcal||0,p:+it.p||0,c:+it.c||0,f:+it.f||0,n:1});}));
  return [...m.values()].sort((a,b)=>b.n-a.n).slice(0,30);
}
/* ---------- AI context ---------- */
const COACH_RULES=`你是一位专业、务实的私人力量与体能教练，也懂运动营养。下面是用户在健身记录网页「练迹」里的资料和训练数据。回答时请遵守：
1. 用简体中文，语气直接、友好，像教练当面说话，不说空话。
2. 建议要基于数据：引用具体日期、重量、次数和组数；给计划时写清动作、组数×次数、重量或 RPE、组间休息。
3. 用简短小标题和要点组织；排课表可以用 Markdown 表格。一般控制在 400 字以内，用户要详细计划时可以更长。
4. 数据不够时直接说缺什么，并在现有信息下给一个合理的默认建议。
5. 安全第一：涉及疼痛、伤病、心血管症状或极端节食时，建议先咨询医生或康复师，不做诊断。
6. 不编造用户没有记录的数据。标记为示例的数据不是用户本人的真实记录。`;
const COACH_ADV=`
【用户是高水平训练者】用户有多年系统训练经验，请按教练对教练、同行交流的标准回答：
7. 不要把大众指南当硬性规则复述，例如“每肌群每周 10–20 组”“每周休息 1–2 天”“单次训练别超过 1 小时”。用户选择每天训练，就在这个前提下管理疲劳：轮换重日和轻日、调整单次课容量和动作选择，而不是劝他休息；只有数据显示表现在下滑时才建议减量或减载。
8. 用高阶指标分析：主项预估 1RM 的趋势（有 RPE 时按 RPE 折算）、有效组（离力竭 3 次以内）而不是总组数、单次课同一肌群的组数、同类动作的重复、刺激和疲劳的比值、主项频率和专项性、有氧对力量的干扰（方式、跑量、和力量课的间隔）、减脂速度（每周体重变化占体重的 %）、能量可用性、训练日和休息日的碳水分配、每餐蛋白质分配。
9. 处方要能直接执行：主项写顶组的 RPE 或 %1RM，加回退组（例如顶组 1×3 @RPE8，回退组 −8–10% 做 3×3），并写递进规则；辅助动作写 RIR 目标和加重条件。简短说明为什么这样安排。
10. 判断热量缺口时，公式估算对高训练量的人误差大（±400–500 千卡很常见），优先看体重的 7 天平均趋势和力量表现。数据不够就明说不确定，不要据此下强结论。
11. 语气直接，指出问题就够了，不需要鼓励性的客套话，也不需要新手式的安全提醒（伤病、疼痛相关的除外）。
12. 用户记录里组数很多、每组重量和次数完全一样、又没有 RPE 时，指出这些组可能不全是有效组，并让用户补记 RPE，而不是只说“训练量太大”。`;
const coachRules=()=>COACH_RULES+(isAdv(P())?COACH_ADV:'');
const reviewAsk=()=>{const p=P()||{},adv=isAdv(p),d=+p.days||0;
  return `请写一份「本周训练点评」，分三部分：
### 做得好的
### 需要注意
### 接下来 7 天怎么练
最后一部分按天列出（例如「周四：……」），写清主要动作、组数×次数、目标重量或 RPE。${d?`用户计划每周训练 ${d} 天，按这个天数排。`:''}${adv?'主项写顶组 RPE 和回退组，辅助动作写 RIR；需要注意的部分要按严重程度排序，并说明依据。全文 500 字左右。':'全文 350 字左右。'}如果记录很少，直接说明，并给一个适合起步的一周安排。`;};
function workoutLine(w){
  const d=pd(w.date);
  const ex=(w.exercises||[]).map(e=>`${e.name}(${exGroup(e)}) ${validSets(e).map(s=>`${+s.w>0?fmt(s.w)+'kg':'自重'}×${s.r}${setRpe(s)!=null?'@RPE'+fmt(setRpe(s)):''}${FS_LABEL[s.fs]?'（'+FS_LABEL[s.fs]+'）':''}`).join(', ')}`).filter(Boolean).join('；');
  const ca=(w.cardio||[]).map(c=>fmtCardio(c,true,w.date)).join('；');
  return `- ${w.date} ${WD[d.getDay()]}${w.title?` 「${w.title}」`:''}：${ex||'无力量训练'}${ca?` ｜有氧：${ca}`:''}${w.duration?` ｜时长 ${w.duration} 分钟`:''}${w.rpe?` ｜RPE ${w.rpe}`:''}${w.notes?` ｜备注：${w.notes}`:''}${w.example?' ｜（示例数据）':''}`;
}
function buildContext(){
  const p=P()||{},L=[],t=todayStr(),ws=W(),now=NOW();
  const pf=[['性别',p.sex],['年龄',p.age&&p.age+' 岁'],['身高',p.height&&p.height+' cm'],['训练目标',p.goal],['训练经验',p.level],['计划每周训练',p.days&&p.days+' 天'],['可用器械',p.equipment],['伤病或限制',p.injuries],['其他',p.notes]].filter(x=>x[1]);
  L.push('【用户资料】',pf.length?pf.map(x=>`${x[0]}：${x[1]}`).join('；'):'（用户还没填写个人资料）');
  L.push(`【今天】${t} ${WD[now.getDay()]}`);
  L.push(`【训练记录】共 ${ws.length} 次${ws.length?`，最早 ${ws[ws.length-1].date}，最近 ${ws[0].date}`:''}`);
  const recent=ws.filter(w=>{const a=daysBetween(w.date,t);return a>=0&&a<=35;}).slice(0,30);
  if(recent.length){L.push('【最近 5 周训练明细】（格式：动作(肌群) 重量×次数[@RPE]，逗号分隔的每一项是一组；没写 RPE 表示用户没记）');recent.forEach(w=>L.push(workoutLine(w)));}
  if(ws.length){L.push('【近 12 周每周汇总】（周一开始）');weekly(12).forEach(k=>{if(!k.sessions)return;L.push(`- ${md2(k.start)} 这周：${k.sessions} 次，训练量 ${fmtInt(k.vol)} kg${k.cardio?`，有氧 ${k.cardio} 分钟`:''}；组数 ${Object.entries(k.sets).map(([g,n])=>`${g}${n}`).join(' ')||'无'}${k.current?'（本周进行中）':''}`);});}
  const lifts=liftData().slice(0,8);
  if(lifts.length){L.push('【主要动作预估 1RM（Epley；有 RPE 时把剩余次数也算进去）】');lifts.forEach(l=>{const sm=liftSummary(l);L.push(`- ${l.name}：近 4 周最好 ${fmt(sm.cur.e1)} kg（${fmt(sm.cur.set.w)}kg×${sm.cur.set.r}${setRpe(sm.cur.set)!=null?'@RPE'+fmt(setRpe(sm.cur.set)):''}，${sm.cur.date}）${sm.prev!=null?`；4–8 周前最好 ${fmt(sm.prev)} kg`:''}`);});}
  const bs=B().slice(-15);
  if(bs.length){L.push('【身体数据（最近 15 条）】');bs.forEach(b=>L.push(`- ${b.date}${b.weight?` 体重 ${b.weight}kg`:''}${b.bodyFat?` 体脂 ${b.bodyFat}%`:''}${b.waist?` 腰围 ${b.waist}cm`:''}${b.steps?` 步数 ${b.steps}`:''}${b.notes?` 备注：${b.notes}`:''}${b.example?'（示例数据）':''}`));}
  const ew=energyWeek().filter(x=>!x.E.missing.length);
  if(ew.length){const avg=ew.reduce((a,x)=>a+x.E.total,0)/ew.length,last=ew[ew.length-1],te=last.E;
    L.push(`【每日消耗估算】近 ${ew.length} 天平均约 ${fmtInt(r10(avg))} 千卡/天。${last.ds}：基础代谢约 ${fmtInt(r10(te.bmr))}（${te.method}），日常活动与消化约 ${fmtInt(r10(te.neat))}（${te.neatNote}），训练约 ${fmtInt(r10(te.ex.kcal))}，合计约 ${fmtInt(r10(te.total))}。这些是估算，误差约 ±10–15%。`);}
  const dl=[];
  for(let i=0;i<7;i++){const ds=ymd(addDays(now,-i)),s=dayIntake(ds);if(s.kcal>0){const its=dayItems(ds),pm=MEALS.map(m=>{const a=its.filter(x=>(MEALS.includes(x.meal)?x.meal:'加餐')===m);return a.length?`${m} ${Math.round(sumItems(a).p)} g`:'';}).filter(Boolean);dl.push(`- ${ds}${i===0?'（今天，可能还没吃完）':''}：${fmtInt(s.kcal)} 千卡，蛋白质 ${Math.round(s.p)} g，碳水 ${Math.round(s.c)} g，脂肪 ${Math.round(s.f)} g${pm.length>1?`（各餐蛋白质：${pm.join('、')}）`:''}`);}}
  if(dl.length){
    L.push('【饮食记录（近 7 天）】',...dl);
    const ti=dayItems(t);
    if(ti.length)L.push('今天吃了：'+MEALS.map(m=>{const its=ti.filter(x=>(MEALS.includes(x.meal)?x.meal:'加餐')===m);return its.length?`${m}：${its.map(x=>`${x.name}${x.unit?`（${x.unit}）`:''}${(+x.qty||1)!==1?` ×${x.qty}`:''} ${Math.round((+x.kcal||0)*(+x.qty||1))} 千卡`).join('、')}`:'';}).filter(Boolean).join('；'));
  }else L.push('【饮食记录】用户还没有记录饮食。');
  const ad=adaptiveTDEE();
  if(ad)L.push(`【按饮食和体重反推的实际消耗】约 ${fmtInt(r10(ad.tdee))} 千卡/天（${ad.n} 天饮食记录，体重每周 ${sign(ad.slopeWk,2)} kg）。`);
  const tips=computeTips();
  if(tips.length){L.push('【页面规则检测到的提示】');tips.forEach(x=>L.push(`- ${x.t}：${x.d}`));}
  if(exampleCount())L.push('注意：上面有一部分是页面自带的示例数据（已标注），不是用户本人的记录。');
  return L.join('\n');
}
function parsePrompt(text,hasImg){
  return `你是健身记录助手。把用户的描述${hasImg?'和图片（可能是手写训练记录、健身或跑步 App 截图、体脂秤报告）':''}解析成结构化数据。
今天是 ${todayStr()}（${WD[NOW().getDay()]}）。
只回复一个 JSON 对象，不要其他文字。格式示例：
{"workout":{"date":"YYYY-MM-DD","title":"腿日","exercises":[{"name":"深蹲","group":"腿","sets":[{"w":100,"r":5,"rpe":8}]}],"cardio":[{"type":"爬坡","min":30,"speed":4.5,"km":null,"incline":12,"hr":135,"kcal":null}],"duration":60,"rpe":8,"notes":""},"body":{"date":"YYYY-MM-DD","weight":72.5,"bodyFat":null,"waist":null,"steps":null}}
规则：
- w 是重量（kg），r 是次数。“5x5”“5×5”“5组5次”都表示 5 组、每组 5 次，要展开成 5 个 set；“3x8-10”取 8。
- 递增组如“60kg 10次，80kg 8次，100kg 5次”要逐组写出。
- 用户说了 RPE 或 RIR 时，写进对应那一组的 rpe（RIR 2 = RPE 8，“最后一组 RPE 9”只写最后一组，“都是 RPE 8”每组都写）；没说就不要写 rpe，不要自己猜。
- 磅（lb）换算成 kg 保留 1 位小数；自重动作 w 写 0，负重引体等写附加重量。
- group 只能是：胸、背、腿、肩、手臂、核心、全身、其他。
- 动作名尽量用这些标准叫法：${LIB.map(x=>x[0]).join('、')}。
- 有氧 type 尽量用：${CARDIO.join('、')}（跑步机上调坡度走路记为“爬坡”）。min 是分钟；speed 是速度 km/h（跑步机上显示的速度；配速 6 分/公里 = 10 km/h）；km 是距离（公里，游泳的米数要换算，如 1500 米 = 1.5）；incline 是坡度 %；hr 是平均心率；kcal 只写机器或手表显示的消耗千卡，用户没说就写 null，不要自己估算；没有的写 null。
- 日期没说就是今天；“昨天”“周一”等换算成过去最近的那一天。
- duration 是整场训练分钟数，rpe 是 1–10 的整体主观强度，没提到就 null。title 根据内容起一个简短标题。
- 没有训练内容时 workout 为 null；没有体重、体脂率（%）、腰围（cm）、当天步数（steps）时 body 为 null。
用户描述：
"""
${text||'（只有图片）'}
"""`;
}

const clampI=(v,a,b)=>Math.min(b,Math.max(a,Math.round(v)));
function fitPlanAsk(){
  const dates=Array.from({length:7},(_,i)=>{const d=addDays(NOW(),i+1);return `${WD[d.getDay()]} ${md2(d)}`;}).join('、');
  return `请按上面的数据，为用户排从明天开始 7 天的训练计划（${dates}），要导入到用户手机上的练迹 App（安卓力量训练记录 App，带组间休息计时）。只回复一个 JSON 对象，不要其他文字。格式示例：
{"plans":[{"name":"周四 腿（重）","exercises":[{"name":"深蹲","sets":4,"reps":3,"weightKg":130,"restSeconds":240,"note":"第 1 组顶组 142.5 kg @RPE8"},{"name":"罗马尼亚硬拉","sets":3,"reps":8,"weightKg":90,"restSeconds":150,"note":"RIR 2"},{"name":"平板支撑","sets":3,"durationSec":60,"restSeconds":60}],"cardio":[{"name":"爬坡","min":30,"speed":4.5,"incline":13}],"cardioNote":"力量后接着做；今天不跑步"}]}
规则：
- 7 天每天一项，name 以星期开头，例如“周四 腿（重）”“周日 休息”，不超过 12 个字，各项 name 不能重复。
- 休息日或只有有氧的日子，exercises 写空数组。
- 动作名只用这些标准叫法：${LIB.map(x=>x[0]).join('、')}。
- 同一天里同一个动作只能出现一次（App 每个动作一天只开一次）。顶组和回退组重量不同时，weightKg 写回退组重量，sets 写总组数，在 note 里写清顶组。
- weightKg：用户记录里有这个动作，就按记录、RPE 和进步规则给出具体重量（按 2.5 kg 取整，哑铃写单只重量）；自重动作写 0，负重引体之类写附加重量。
- 计时动作（${TIMED.join('、')}）写 durationSec，不写 reps。
- restSeconds：主项 180–300，复合辅助动作 90–150，孤立动作 60–90。
- 有氧不要放进 exercises，写在 cardio 数组里（会一起导入 App）：name 只用这些叫法：${CARDIO.join('、')}；min 是分钟；跑步机或爬坡写 speed（km/h）和 incline（坡度 %），其他写 null。cardioNote 用一句话补充时间安排（比如“傍晚 5 点跑，和力量隔开 4 小时以上”），可以不写。遵守力量和跑步隔开、重腿日前一天不跑长距离的原则。
- note 不超过 20 个字，可以不写。`;
}
/* a hold the AI gave reps instead of seconds: reps that can be seconds are taken as such, else 30 s */
const holdSec=reps=>reps>=10?reps:30;
function normFitPlans(res){
  const seen=new Set();
  return (Array.isArray(res&&res.plans)?res.plans:[]).slice(0,7).map(pl=>{
    let name=String(pl&&pl.name||'').trim().slice(0,16);
    const items=[];
    (Array.isArray(pl&&pl.exercises)?pl.exercises:[]).slice(0,20).forEach(e=>{
      const nm=String(e&&e.name||'').trim().slice(0,30),sets=num(e&&e.sets),reps=num(e&&e.reps),w=num(e&&e.weightKg),rest=num(e&&e.restSeconds);
      let dur=num(e&&e.durationSec);
      if(!(dur>0)&&reps>0&&TIMED.includes(canonName(nm)))dur=holdSec(reps);
      if(!nm||!(sets>0)||!(dur>0||reps>0))return;
      const it={name:nm,sets:clampI(sets,1,20),reps:dur>0?null:clampI(reps,1,100),weightKg:dur>0?null:(w!=null&&w>=0&&w<=1000?Math.round(w*4)/4:null),durationSec:dur>0?clampI(dur,5,3600):null,restSeconds:rest!=null&&rest>=0?clampI(rest,0,900):null,note:String(e&&e.note||'').trim().slice(0,40)};
      const same=items.find(x=>x.name===it.name);
      if(same){same.sets=Math.min(20,same.sets+it.sets);same.note=[same.note,it.note].filter(Boolean).join('；').slice(0,60);}else items.push(it);
    });
    if(!name)return null;
    let k=2;const base=name;while(seen.has(name))name=`${base.slice(0,13)} ${k++}`;seen.add(name);
    const cardio=(Array.isArray(pl&&pl.cardio)?pl.cardio:[]).slice(0,4).map(c=>{const nm=String(c&&c.name||'').trim().slice(0,12),mi=num(c&&c.min),sp=num(c&&c.speed),inc=num(c&&c.incline);
      return nm&&mi>0?{name:nm,min:clampI(mi,5,300),speed:sp>0&&sp<=25?Math.round(sp*10)/10:null,incline:inc!=null&&inc>=-5&&inc<=30?Math.round(inc*2)/2:null}:null;}).filter(Boolean);
    const note=String(pl&&(typeof pl.cardio==='string'?pl.cardio:pl.cardioNote)||'').trim().slice(0,80);
    return {name,exercises:items,cardio,cardioNote:note};
  }).filter(Boolean);
}
const fitPlanFile=plans=>({format:'lianji-plan',formatVersion:1,exportedAt:NOW().toISOString(),
  plans:plans.filter(pl=>pl.exercises.length||pl.cardio.length).map(pl=>({name:pl.name,exercises:[
    ...pl.exercises.map(e=>({name:e.name,libraryId:LJ2FIT[e.name]||null,sets:e.sets,reps:e.reps,weightKg:e.weightKg,durationSec:e.durationSec,restSeconds:e.restSeconds})),
    ...pl.cardio.map(c=>({name:c.name,libraryId:LJ2FIT_CARDIO[c.name]||null,sets:1,reps:null,weightKg:null,durationSec:null,restSeconds:null,cardioMin:c.min,speedKmh:c.speed,inclinePct:c.incline}))]}))});
/* Cloud rows -> the documents above. raw holds the tables the 练迹 App syncs, as Maps in the order they
   were read: exercises, plans, sessions, sets, meals (meal_items), body (body_logs, by date), profile, advice
   (the latest coach_notes row). The web version (cloud.js) and the coach function both read data through this. */
const TIMED_MARK='〔计时〕';
function rowsToDocs(raw){
  const round1=v=>Math.round(v*10)/10;
  const strengthName=ex=>(ex.library_id&&FIT2LJ[ex.library_id])||ex.name;
  const cardioName=ex=>(ex.library_id&&FIT_CARDIO[ex.library_id])||ex.name;
  const groupOf=name=>LIBMAP[name]||guessGroup(name)||'其他';
  const bySession=new Map();
  for(const s of raw.sets.values()){
    if(s.status==='PENDING')continue;
    if(!bySession.has(s.session_id))bySession.set(s.session_id,[]);
    bySession.get(s.session_id).push(s);
  }
  function toWorkoutDoc(se){
    const sets=(bySession.get(se.id)||[]).slice();
    // Exercises in the order they were done: a set's modified time is when it was logged.
    sets.sort((a,b)=>a.client_modified_at-b.client_modified_at||a.set_number-b.set_number);
    const groups=new Map();
    for(const s of sets){if(!groups.has(s.exercise_id))groups.set(s.exercise_id,[]);groups.get(s.exercise_id).push(s);}
    const exercises=[],cardio=[],timed=[];
    const fromFit=se.source==='fit';
    for(const [eid,list] of groups){
      const e=raw.exercises.get(eid);
      if(!e)continue;
      list.sort((a,b)=>a.set_number-b.set_number);
      if(e.type==='CARDIO'){
        for(const s of list){
          const sec=s.duration_sec??(e.cardio_fixed_dimension==='TIME'?e.fixed_value:null);
          const m=s.distance_m??(e.cardio_fixed_dimension==='DISTANCE'?e.fixed_value:null);
          cardio.push({type:cardioName(e),min:sec?round1(sec/60):null,speed:s.speed_kmh??null,
            km:m?Math.round(m/10)/100:null,incline:s.incline_pct??null,hr:s.avg_hr??null,kcal:s.kcal??null});
        }
      }else if(e.type==='TIMED'){
        const secs=list.map(s=>s.duration_sec||s.reps).filter(v=>v>0);
        if(secs.length)timed.push(`${e.name} ${secs.map(v=>v+' 秒').join(' / ')}`);
      }else{
        const name=strengthName(e);
        const out=list.filter(s=>s.reps>0).map(s=>{
          const o={w:s.weight_kg??0,r:s.reps};
          if(s.rpe!=null)o.rpe=s.rpe;
          if(fromFit&&s.status)o.fs=s.status; // Fit's 轻松 / 吃力 / 没做完
          return o;
        });
        if(out.length)exercises.push({name,group:groupOf(name),sets:out});
      }
    }
    const started=Date.parse(se.started_at),done=se.completed_at?Date.parse(se.completed_at):null;
    const plan=se.plan_id&&raw.plans.get(se.plan_id);
    const notes=[se.notes,timed.length?TIMED_MARK+timed.join('；'):''].filter(Boolean).join('\n');
    return {id:se.id,date:se.date,title:se.title||(plan&&plan.name)||'',exercises,cardio,
      duration:se.duration_min??(done&&started?Math.round((done-started)/60000):null),
      rpe:se.rpe??null,notes,...(fromFit?{src:'fit'}:{}),
      createdAt:started||Number(se.client_modified_at),updatedAt:Number(se.client_modified_at)};
  }
  const workouts=[...raw.sessions.values()].filter(s=>s.status==='COMPLETED').map(toWorkoutDoc);
  const body=[...raw.body.values()].map(b=>({id:'b-'+b.date,date:b.date,weight:b.weight_kg,bodyFat:b.body_fat_pct,
    waist:b.waist_cm,steps:b.steps,notes:b.notes||'',updatedAt:Number(b.client_modified_at)}));
  const days=new Map();
  for(const m of raw.meals.values()){if(!days.has(m.date))days.set(m.date,[]);days.get(m.date).push(m);}
  const meals=[...days.entries()].map(([date,items])=>({id:'d-'+date,date,
    items:items.sort((a,b)=>a.client_modified_at-b.client_modified_at).map(m=>({id:m.id,meal:m.meal,name:m.name,
      unit:m.unit||'',qty:m.qty,kcal:m.kcal,p:m.protein_g,c:m.carbs_g,f:m.fat_g,src:m.src||'manual',t:Number(m.client_modified_at)})),
    updatedAt:Math.max(...items.map(m=>Number(m.client_modified_at)))}));
  const settings=[],p=raw.profile;
  if(p)settings.push({id:'profile',sex:p.sex||'',age:p.age,height:p.height_cm,days:p.days_per_week,goal:p.goal||'',
    level:p.level||'',activity:p.activity||'',equipment:p.equipment||'',injuries:p.injuries||'',notes:p.notes||'',
    updatedAt:Number(p.client_modified_at)});
  if(raw.advice)settings.push({id:'advice',text:raw.advice.text,createdAt:Date.parse(raw.advice.created_at),truncated:false});
  return {workouts,body,meals,settings};
}

/* AI requests. Each task's prompt is built here, from the data in src (advice() is the latest weekly review).
   The web version sends only the task and the coach function builds the same prompt from the cloud data;
   the claude.ai page builds it itself. json: the answer must be one JSON object. tier: the 快速 / 标准 / 深入
   choice, when the task sets one. */
const AI_TASKS={chat:{json:false,data:true},review:{json:false,data:true},plan:{json:true,data:true},food:{json:true,data:false},parse:{json:true,data:false}};
const AI_TIERS=['quick','default','complex'];
/** The chat so far, ending with the new question: the last 12 turns, starting with a question. */
function chatTurns(h){
  const t=(Array.isArray(h)?h:[]).filter(m=>m&&(m.role==='user'||m.role==='assistant')&&typeof m.content==='string'&&m.content)
    .slice(-12).map(m=>({role:m.role,content:m.content}));
  while(t.length&&t[0].role!=='user')t.shift();
  return t;
}
/** p: chat {history, tier}; food and parse {text, hasImg}; review and plan nothing. */
function taskInput(task,p={}){
  const text=String(p.text||''),hasImg=!!p.hasImg;
  if(task==='chat')return {input:[{role:'user',content:coachRules()+'\n\n'+buildContext()+'\n\n以上是我的资料和记录，下面是我的问题。'},...chatTurns(p.history)],
    json:false,tier:AI_TIERS.includes(p.tier)?p.tier:'default'};
  if(task==='review')return {input:coachRules()+'\n\n'+buildContext()+'\n\n'+reviewAsk(),json:false};
  if(task==='plan'){
    const a=src.advice&&src.advice(),adv=a&&a.text?`\n\n【最近一次 AI 周点评】\n${a.text}`:'';
    return {input:coachRules()+'\n\n'+buildContext()+adv+'\n\n'+fitPlanAsk(),json:true};
  }
  if(task==='food')return {input:foodPrompt(text,hasImg),json:true};
  if(task==='parse')return {input:parsePrompt(text,hasImg),json:true,tier:hasImg?'default':'quick'};
  return null;
}
return {num,fmt,fmtInt,fmtK,sign,pad,ymd,todayStr,pd,addDays,mondayOf,daysBetween,WD,md2,fmtTime,FITLIB,CAT2GROUP,GROUPS,EXTRA_BY_GROUP,LIB_NAME,canonName,LIB_BY_GROUP,LIB,LIBMAP,nameMatches,GROUP_KEYS,guessGroup,MAIN,BARBELL,TIMED,BIG_LOWER,CARDIO_LIST,CARDIO,fmtCardio,validSets,exGroup,wVol,wSetN,cardioMin,e1rm,setRpe,setE1,isHard,liftName,HINGE,isAdv,FS_LABEL,FIT_RPE,FIT2LJ,FIT_CARDIO,LJ2FIT,LJ2FIT_CARDIO,fmtSets,W,B,exampleCount,sumVol,groupSets,weekly,liftData,liftSummary,weightSlope,computeTips,ACT,MET,WALK,r10,cardioMET,r5,cardioSpeed,weightOn,cardioKcal,workoutEnergy,dayEnergy,energyWeek,intakeTarget,intakeAdvice,MEALS,FOODS,r1,rid,dayItems,sumItems,dayIntake,adaptiveTDEE,tdeeBase,foodPrompt,MEAL_ALIAS,normMeal,MEAL_IN_NAME,splitMealName,normFood,frequentFoods,COACH_RULES,COACH_ADV,coachRules,reviewAsk,workoutLine,buildContext,parsePrompt,clampI,fitPlanAsk,normFitPlans,fitPlanFile,LIB_ID,LIB_ALIASES,RUN,TIMED_MARK,rowsToDocs,AI_TASKS,AI_TIERS,chatTurns,taskInput};
}

export { lianjiCore };
