/*
 * AggressiveMode.java: o modo AGRESSIVO do "seguir" e da patrulha: quem o JNPC ataca por iniciativa própria.
 *
 * Decisões do usuário (2026-12-29): agressivo com tudo, menos animais de fazenda, times e laços de amizade,
 * usando a melhor estratégia disponível. Na prática:
 *  - ONDE: tudo à vista a até follow.aggressive_range de quem ele segue, ou dentro do raio da patrulha;
 *  - CHANCE: só começa uma luta com combat.player_min_win_chance (55%) ou mais de chance de vencer, pela
 *    melhor arma (perto ou longe). Neutros e pillagers são contados com o GRUPO em volta: bater num piglin
 *    zumbi chama os outros;
 *  - ANIMAIS: os soltos. Ficam de fora os de fazenda, pelas mesmas regras da caça (HuntRules): cercado, nome,
 *    guia, domesticado, sela, filhote e a população mínima;
 *  - NUNCA: aldeões, vendedores, golens, pets com dono e os tipos da tag jnpc_aggressive_ignored;
 *  - CREEPER: só com arco ou besta e munição, para não provocar uma explosão perto de quem ele segue;
 *  - PILLAGERS: só neste modo o JNPC os enfrenta, se puder vencer o grupo; senão foge, como sempre (quem
 *    pergunta é o RaiderAvoidance, em takesOnRaiders). Os outros mobs da tag jnpc_flee_from (ciclope,
 *    górgona...) continuam sendo evitados: a conta não conhece os poderes deles;
 *  - JOGADORES desconhecidos (sem time nem laço): por sorteio, ou o ataque é sem aviso, ou ele avisa e dá um
 *    tempo sorteado para a pessoa se afastar. Só com o PvP ligado e combat.aggressive_attack_players.
 *
 * A LUTA em si é a de sempre (JnpcCombat): arco de longe, espada e escudo de perto, recuo com vida baixa.
 *
 * CUSTO: a procura roda 1 vez por segundo. A chance de vencer cria uma cópia do mob para a conta, então só é
 * feita nos MAX_CANDIDATES melhores; o teste de cercado fica guardado por hunt.rejected_seconds.
 *
 * CONEXÕES: um objeto por JNPC, criado pelo JnpcCombat, que chama pickTarget e mayKeepFighting.
 */
package dev.imstillhere.ai;

import dev.imstillhere.ImStillHere;
import dev.imstillhere.config.ImStillHereConfig;
import dev.imstillhere.jnpc.FarCombat;
import dev.imstillhere.jnpc.JnpcMessages;
import dev.imstillhere.jnpc.JnpcPlayer;
import dev.imstillhere.task.JnpcTask;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.AbstractGolem;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.entity.npc.Npc;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

/**
 * Escolhe os alvos do modo agressivo.
 */
public class AggressiveMode {

	/** Tipos que o modo agressivo nunca ataca (data/im_still_here/tags/entity_type/jnpc_aggressive_ignored.json). */
	public static final TagKey<EntityType<?>> IGNORED = TagKey.create(Registries.ENTITY_TYPE,
			ResourceLocation.fromNamespaceAndPath(ImStillHere.MOD_ID, "jnpc_aggressive_ignored"));

	/** Quantos candidatos, no máximo, passam pela conta da chance a cada procura. */
	private static final int MAX_CANDIDATES = 6;

	/** Raio (blocos) em volta do alvo em que outros do mesmo grupo entram na conta da chance. */
	private static final double GROUP_RANGE = 16.0;

	/** Folga (blocos) além da área antes de largar um jogador que está indo embora. */
	private static final double INTRUDER_TOLERANCE = 4.0;

	/** Um jogador fora de vista por este tempo (ticks; 600 = 30 s) é esquecido: na volta, o sorteio recomeça. */
	private static final long FORGET_INTRUDER_TICKS = 600L;

	/** Por quanto tempo (ticks; 200 = 10 s) vale a decisão de enfrentar pillagers, renovada enquanto houver um. */
	private static final long RAIDER_DECISION_TICKS = 200L;

	/**
	 * Um jogador desconhecido visto na área.
	 *
	 * @param attackAt a partir de que tick do jogo atacá-lo
	 * @param lastSeen o último tick em que foi visto
	 */
	private record Intruder(long attackAt, long lastSeen) {
	}

	/** O cérebro do JNPC. */
	private final JnpcBrain brain;

	/** Os jogadores desconhecidos já notados, por UUID. */
	private final Map<UUID, Intruder> intruders = new HashMap<>();

	/** Animais protegidos (ex.: num cercado) e até que tick não testá-los de novo. */
	private final Map<UUID, Long> protectedUntil = new HashMap<>();

	/** Até que tick vale a última decisão sobre pillagers. */
	private long raiderDecisionUntil;

	/** A última decisão sobre pillagers: {@code true} = enfrentar. */
	private boolean fightRaiders;

	/**
	 * Cria o modo agressivo de um JNPC (só age quando a tarefa pede: {@link #isOn}).
	 *
	 * @param brain o cérebro
	 */
	public AggressiveMode(JnpcBrain brain) {
		this.brain = brain;
	}

	/**
	 * Diz se a tarefa de agora está no modo agressivo.
	 *
	 * @return {@code true} no "seguir" ou na patrulha agressivos
	 */
	public boolean isOn() {
		if (this.brain.behavior() instanceof FollowBehavior follow) {
			return follow.mode() == JnpcTask.FollowMode.AGGRESSIVE;
		}
		PatrolBehavior patrol = this.brain.currentPatrol();
		return patrol != null && patrol.mode() == ImStillHereConfig.PatrolMode.AGGRESSIVE;
	}

	/**
	 * Procura o melhor alvo por iniciativa: primeiro quem já está atrás do JNPC ou de quem ele segue, depois
	 * o mais perto, desde que a chance de vencer baste. Também avisa os jogadores desconhecidos.
	 *
	 * @param skip inimigos de que o JNPC já desistiu
	 * @return o alvo, ou {@code null}
	 */
	public @Nullable LivingEntity pickTarget(Predicate<LivingEntity> skip) {
		JnpcPlayer jnpc = this.brain.jnpc();
		AABB area = this.searchArea();
		if (area == null) {
			return null;
		}
		long now = jnpc.level().getGameTime();
		this.intruders.values().removeIf(intruder -> now - intruder.lastSeen() > FORGET_INTRUDER_TICKS);
		this.protectedUntil.values().removeIf(until -> until <= now);
		ServerPlayer followed = this.followed();
		Comparator<LivingEntity> order = Comparator
				.comparing((LivingEntity entity) -> !(entity instanceof Mob mob && mob.getTarget() != null
						&& (mob.getTarget() == jnpc || mob.getTarget() == followed)))
				.thenComparingDouble(jnpc::distanceToSqr);
		List<LivingEntity> candidates = jnpc.level().getEntitiesOfClass(LivingEntity.class, area, entity -> entity != jnpc
						&& this.isInArea(entity, 0.0) && !skip.test(entity)
						&& (entity instanceof Player player ? this.isStranger(player) : this.isAllowedMob(entity))
						&& jnpc.hasLineOfSight(entity))
				.stream().sorted(order).limit(MAX_CANDIDATES).toList();
		for (LivingEntity candidate : candidates) {
			if (candidate instanceof ServerPlayer player) {
				if (this.canBeat(player) && this.isTimeToAttack(player, now)) {
					return player;
				}
			} else if (!(candidate instanceof Animal animal && this.isFarmAnimal(animal, now)) && this.canBeat(candidate)) {
				return candidate;
			}
		}
		return null;
	}

	/**
	 * Diz se vale continuar uma luta que o modo agressivo começou contra um mob: o modo segue ligado, o mob
	 * continua permitido (ex.: não foi domesticado no meio) e, seguindo alguém, o JNPC não se afastou demais.
	 *
	 * @param enemy o mob
	 * @return {@code true} para continuar
	 */
	public boolean mayKeepFighting(LivingEntity enemy) {
		if (!this.isOn() || !this.isAllowedMob(enemy)) {
			return false;
		}
		if (!(this.brain.behavior() instanceof FollowBehavior)) {
			return true;
		}
		ServerPlayer followed = this.followed();
		double limit = ImStillHereConfig.FOLLOW_CHASE_LIMIT.get();
		return followed != null && this.brain.jnpc().distanceToSqr(followed) <= limit * limit;
	}

	/**
	 * Diz se um jogador que o JNPC atacou por iniciativa já saiu da área (ou virou amigo): a luta acaba. Uma
	 * luta que o jogador começou não passa por aqui.
	 *
	 * @param player o jogador
	 * @return {@code true} para largar a luta
	 */
	public boolean hasLeft(Player player) {
		return this.intruders.containsKey(player.getUUID())
				&& (!this.isOn() || !this.isInArea(player, INTRUDER_TOLERANCE) || !this.isStranger(player));
	}

	/**
	 * Diz se o JNPC deve enfrentar os pillagers em vez de fugir: modo agressivo, vida boa e chance de vencer o
	 * grupo. A decisão vale por alguns segundos: refeita a cada tick, ela mudaria a cada golpe levado e o
	 * JNPC ficaria indo e voltando.
	 *
	 * @param raider o pillager à vista
	 * @return {@code true} para lutar
	 */
	public boolean takesOnRaiders(LivingEntity raider) {
		if (!(raider instanceof Raider) || !this.isOn() || this.brain.combat().isLowHealth()) {
			return false;
		}
		long now = this.brain.jnpc().level().getGameTime();
		if (now >= this.raiderDecisionUntil) {
			this.fightRaiders = this.canBeat(raider);
			this.raiderDecisionUntil = now + RAIDER_DECISION_TICKS;
			ImStillHere.LOGGER.info("JNPC of {} (aggressive) will {} the raiders around {}", this.brain.jnpc().getScoreboardName(),
					this.fightRaiders ? "fight" : "flee from", raider.getName().getString());
		} else if (this.fightRaiders && this.brain.combat().target() == raider) {
			this.raiderDecisionUntil = now + RAIDER_DECISION_TICKS; // no meio da luta: mantém a decisão
		}
		return this.fightRaiders;
	}

	// ------------------------------------------------------------------------------------------
	// Área
	// ------------------------------------------------------------------------------------------

	/**
	 * Quem o JNPC segue, se a tarefa é seguir.
	 *
	 * @return o jogador, ou {@code null}
	 */
	private @Nullable ServerPlayer followed() {
		return this.brain.behavior() instanceof FollowBehavior follow ? follow.target(this.brain) : null;
	}

	/**
	 * A caixa onde procurar: em volta de quem ele segue ou da base.
	 *
	 * @return a caixa, ou {@code null} se o modo está desligado ou o centro está em outra dimensão
	 */
	private @Nullable AABB searchArea() {
		JnpcPlayer jnpc = this.brain.jnpc();
		if (!this.isOn()) {
			return null;
		}
		if (this.brain.behavior() instanceof FollowBehavior) {
			ServerPlayer followed = this.followed();
			return followed == null || followed.level() != jnpc.level() ? null
					: followed.getBoundingBox().inflate(ImStillHereConfig.FOLLOW_AGGRESSIVE_RANGE.get());
		}
		PatrolBehavior patrol = this.brain.currentPatrol();
		if (patrol == null || this.brain.home().level() != jnpc.level()) {
			return null;
		}
		return new AABB(this.brain.home().blockPos()).inflate(patrol.radius(), ImStillHereConfig.COMBAT_INVADER_VERTICAL_RANGE.get(),
				patrol.radius());
	}

	/**
	 * Diz se uma entidade está na área do modo agressivo (a caixa da procura é quadrada; a área é redonda).
	 *
	 * @param entity    a entidade
	 * @param tolerance folga em blocos
	 * @return {@code true} se está
	 */
	private boolean isInArea(LivingEntity entity, double tolerance) {
		if (this.brain.behavior() instanceof FollowBehavior) {
			ServerPlayer followed = this.followed();
			double range = ImStillHereConfig.FOLLOW_AGGRESSIVE_RANGE.get() + tolerance;
			return followed != null && followed.level() == entity.level() && followed.distanceToSqr(entity) <= range * range;
		}
		PatrolBehavior patrol = this.brain.currentPatrol();
		return patrol != null && this.brain.home().horizontalDistanceTo(entity) <= patrol.radius() + tolerance;
	}

	// ------------------------------------------------------------------------------------------
	// Quem pode ser alvo
	// ------------------------------------------------------------------------------------------

	/**
	 * Diz se um mob pode ser alvo, sem olhar a chance de vencer nem o cercado (que são contas caras).
	 *
	 * @param entity a entidade
	 * @return {@code true} se pode
	 */
	private boolean isAllowedMob(LivingEntity entity) {
		if (!(entity instanceof Mob) || !entity.isAlive() || entity.isRemoved() || entity.isInvulnerable()) {
			return false; // também tira os suportes de armadura, que o jogo trata como seres vivos
		}
		if (entity instanceof AbstractGolem || entity instanceof Npc || entity.getType().is(IGNORED)) {
			return false;
		}
		if (entity instanceof OwnableEntity ownable && ownable.getOwnerUUID() != null) {
			return false; // pet de alguém
		}
		if (RaiderAvoidance.isFleeFrom(entity)) {
			return entity instanceof Raider; // pillagers: a chance decide; ciclope, górgona...: sempre evitar
		}
		if (CombatTargets.isCreeper(entity)) {
			return CombatEquipment.rangedSlot(this.brain.jnpc()) != CombatEquipment.NOT_FOUND;
		}
		if (entity instanceof Animal animal && HuntRules.protectionReason(animal) != null) {
			return false; // nome, guia, domesticado, sela ou filhote
		}
		// Peixes, lulas e morcegos ficam de fora: não são hostis, animais de terra nem neutros que revidam.
		return entity instanceof Enemy || entity instanceof Animal || entity instanceof NeutralMob;
	}

	/**
	 * Diz se é um animal de fazenda: preso num cercado, ou dos últimos adultos da espécie por perto (a segunda
	 * proteção, para quando o teste do cercado falha). A resposta "sim" fica guardada por um tempo.
	 *
	 * @param animal o animal
	 * @param now    o tick atual do jogo
	 * @return {@code true} para poupá-lo
	 */
	private boolean isFarmAnimal(Animal animal, long now) {
		if (this.protectedUntil.containsKey(animal.getUUID())) {
			return true;
		}
		if (animal instanceof Enemy) {
			return false; // hostil que também é "animal" (ex.: o hoglin): não é criação
		}
		int radius = ImStillHereConfig.PATROL_PEN_RADIUS.get();
		boolean farm = HuntRules.countAdults(animal, radius) <= ImStillHereConfig.PATROL_MIN_ADULTS.get()
				|| HuntRules.isPenned((ServerLevel) animal.level(), animal.blockPosition(), radius);
		if (farm) {
			this.protectedUntil.put(animal.getUUID(), now + ImStillHereConfig.ticks(ImStillHereConfig.HUNT_REJECTED_SECONDS));
		}
		return farm;
	}

	/**
	 * Diz se é um jogador que o modo agressivo pode atacar: real, em sobrevivência, visível, com o PvP valendo
	 * entre os dois e sem time nem laço de amizade.
	 *
	 * @param player o jogador
	 * @return {@code true} se é um desconhecido
	 */
	private boolean isStranger(Player player) {
		JnpcPlayer jnpc = this.brain.jnpc();
		if (!ImStillHereConfig.COMBAT_AGGRESSIVE_ATTACK_PLAYERS.get() || !(player instanceof ServerPlayer) || player instanceof JnpcPlayer
				|| !player.isAlive() || player.isSpectator() || player.getAbilities().invulnerable || player.isInvisible()) {
			return false;
		}
		// canHarmPlayer: a regra do próprio jogo (pvp do servidor e fogo amigo dos times).
		return jnpc.canHarmPlayer(player) && !FollowTolerance.isFriend(jnpc, player, this.followed());
	}

	/**
	 * Decide se já é hora de atacar um jogador desconhecido. Na primeira vez que o vê, sorteia: atacar sem
	 * aviso, ou avisar e esperar um tempo sorteado.
	 *
	 * @param player o jogador
	 * @param now    o tick atual do jogo
	 * @return {@code true} para atacar agora
	 */
	private boolean isTimeToAttack(ServerPlayer player, long now) {
		JnpcPlayer jnpc = this.brain.jnpc();
		Intruder known = this.intruders.get(player.getUUID());
		if (known == null) {
			boolean surprise = jnpc.getRandom().nextDouble() < ImStillHereConfig.COMBAT_AGGRESSIVE_SURPRISE_CHANCE.get();
			long wait = 0L;
			if (!surprise) {
				double min = ImStillHereConfig.COMBAT_AGGRESSIVE_WARN_MIN_SECONDS.get();
				double max = Math.max(min, ImStillHereConfig.COMBAT_AGGRESSIVE_WARN_MAX_SECONDS.get());
				wait = Math.round((min + jnpc.getRandom().nextDouble() * (max - min)) * 20.0);
				String warning = JnpcMessages.pick(JnpcMessages.AGGRESSIVE_WARNING, jnpc.getRandom(), jnpc.getScoreboardName());
				if (warning != null) {
					this.brain.sayTo(player, warning);
				}
			}
			known = new Intruder(now + wait, now);
			ImStillHere.LOGGER.info("JNPC of {} (aggressive) noticed player {}: {}", jnpc.getScoreboardName(), player.getScoreboardName(),
					surprise ? "attacking without warning" : "warned, attacking in " + wait / 20.0 + " s");
		}
		this.intruders.put(player.getUUID(), new Intruder(known.attackAt(), now));
		return now >= known.attackAt();
	}

	// ------------------------------------------------------------------------------------------
	// Chance de vencer
	// ------------------------------------------------------------------------------------------

	/**
	 * Diz se a chance de vencer basta para começar a luta (combat.player_min_win_chance).
	 *
	 * @param enemy o inimigo
	 * @return {@code true} se basta
	 */
	private boolean canBeat(LivingEntity enemy) {
		JnpcPlayer jnpc = this.brain.jnpc();
		double chance = enemy instanceof Player player ? FarCombat.winChanceAgainstPlayer(jnpc, player)
				: FarCombat.winChanceAgainstGroup(jnpc, this.groupOf(enemy).stream()
						.map(member -> BuiltInRegistries.ENTITY_TYPE.getKey(member.getType())).toList());
		return chance >= ImStillHereConfig.COMBAT_PLAYER_MIN_WIN_CHANCE.get();
	}

	/**
	 * Quem entraria na briga junto: para um pillager, os outros em volta; para um neutro ou um piglin, os da mesma espécie
	 * (o piglin não é um "neutro" para o jogo, mas chama os outros quando apanha).
	 * Um monstro comum conta sozinho (os outros já atacariam de qualquer jeito).
	 *
	 * @param enemy o alvo
	 * @return o grupo, com o alvo
	 */
	private List<LivingEntity> groupOf(LivingEntity enemy) {
		if (!(enemy instanceof Raider) && !(enemy instanceof NeutralMob) && !(enemy instanceof AbstractPiglin)) {
			return List.of(enemy);
		}
		return enemy.level().getEntitiesOfClass(LivingEntity.class, enemy.getBoundingBox().inflate(GROUP_RANGE), other -> other.isAlive()
				&& (other == enemy || (enemy instanceof Raider ? other instanceof Raider : other.getType() == enemy.getType())));
	}
}
