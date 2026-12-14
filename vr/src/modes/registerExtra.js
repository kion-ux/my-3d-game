// Extra modes (MODES-B): 修練場 tutorial + 試練 challenges. Loaded lazily by Modes.init (import.meta.glob).
//   'tutorial'      修練場
//   'challenge'     試練 hub: list panel, or {id} forwards to a challenge ({id:'forbidden', puzzle} too), {list:'forbidden'}
//   'ch_wrecker'    壊し屋        'ch_targets' 的当て        'ch_endless' 無限迎撃
//   'ch_boss'       {boss:'colossus'|'serpent'} 巨像討伐 / 天蛇討伐 (time attack; needs the actor type)
//   'ch_forbidden'  {puzzle: kaze|hyoukyou|dankai|rensa|juuryoku|raisui} 禁術縛り
//   'ch_tameshigiri' 試し斬り (arena dojo deck; sandbox/tameshigiri.js judge)
import { TutorialMode } from './Tutorial.js';
import { ChallengeHub } from './challenges/Hub.js';
import { WreckerChallenge } from './challenges/Wrecker.js';
import { TargetsChallenge } from './challenges/Targets.js';
import { EndlessChallenge, BossChallenge } from './challenges/PveChallenges.js';
import { ForbiddenChallenge } from './challenges/Forbidden.js';
import { TameshigiriChallenge } from './challenges/Tameshigiri.js';

const EXTRA_MODES = [TutorialMode, ChallengeHub, WreckerChallenge, TargetsChallenge, EndlessChallenge, BossChallenge, ForbiddenChallenge, TameshigiriChallenge];

export default function registerExtra(modes) {
  for (const C of EXTRA_MODES) modes.register(C.id, C);
}
