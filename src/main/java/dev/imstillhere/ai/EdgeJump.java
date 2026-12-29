/*
 * EdgeJump.java: o JNPC encurralado pula de uma beira alta quando isso aumenta a chance de sobreviver.
 *
 * A REGRA (pedido do usuário, 2026-12-29; a ideia vem da anotação "Aceitar dano para sobreviver"): jogadores
 * reais aceitam levar dano de queda para escapar de uma luta que perderiam. O JNPC pula só se TUDO isto vale:
 *  - está fugindo, numa beira alta (raids.edge_drop_blocks) e sem saída a pé (quem confere é o RaiderAvoidance);
 *  - a chance de vencer a luta é baixa (abaixo de combat.player_min_win_chance, a mesma do "lutar ou fugir");
 *  - depois do dano da queda sobra pelo menos raids.edge_jump_min_hearts;
 *  - o chão embaixo é seguro (sem lava, fogo, cacto...) e não fica mais perto do perigo. Água com 2 blocos ou
 *    mais de fundura conta como queda sem dano.
 *
 * COMO PULA: o navegador não serve (ele nunca escolhe quedas altas); aqui o JNPC anda reto para fora da beira
 * e solta as teclas no ar, até tocar o chão ou a água.
 *
 * CONEXÕES: criado e usado pelo RaiderAvoidance; a chance vem do FarCombat.
 */
package dev.imstillhere.ai;

import dev.imstillhere.ImStillHere;
import dev.imstillhere.config.ImStillHereConfig;
import dev.imstillhere.jnpc.FarCombat;
import dev.imstillhere.jnpc.JnpcPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Decide e executa o pulo da beira.
 */
final class EdgeJump {

	/** Queda máxima que ele procura (blocos). Só importa para água funda: no chão, o dano limita bem antes. */
	private static final int MAX_DROP = 64;

	/** Quantas colunas para fora da beira precisam ser seguras: ele pode cair um pouco além da primeira. */
	private static final int LANDING_COLUMNS = 2;

	/** Se em tantos ticks ele não saiu da beira (algo o segurou), desiste do pulo. 30 = 1,5 s. */
	private static final int LEAVE_EDGE_TICKS = 30;

	/** Limite total do pulo, por segurança (200 ticks = 10 s; uma queda de 64 blocos leva uns 3 s). */
	private static final int MAX_JUMP_TICKS = 200;

	/** Resistência: cada nível tira 20% do dano (regra do jogo). */
	private static final float RESISTANCE_PER_LEVEL = 0.2F;

	/** Um pouso impossível ou perigoso. */
	private static final float UNSAFE = Float.POSITIVE_INFINITY;

	/** O JNPC. */
	private final JnpcPlayer jnpc;

	/** Para que lado está pulando, ou {@code null} se não está. */
	private @Nullable Direction side;

	/** Ticks desde o começo do pulo. */
	private int ticks;

	/** Se já saiu do chão neste pulo. */
	private boolean airborne;

	/** A vida no começo do pulo (para o log). */
	private float healthBefore;

	/**
	 * Cria o pulo da beira de um JNPC.
	 *
	 * @param jnpc o JNPC
	 */
	EdgeJump(JnpcPlayer jnpc) {
		this.jnpc = jnpc;
	}

	/**
	 * Começa o pulo, se ele compensa (ver A REGRA no topo do arquivo).
	 *
	 * @param danger o perigo do qual ele foge
	 * @param drop   a altura mínima de uma beira alta (raids.edge_drop_blocks)
	 * @return {@code true} se vai pular
	 */
	boolean tryStart(LivingEntity danger, int drop) {
		double chance = danger instanceof Player player ? FarCombat.winChanceAgainstPlayer(this.jnpc, player)
				: FarCombat.winChance(this.jnpc, BuiltInRegistries.ENTITY_TYPE.getKey(danger.getType()));
		if (chance >= ImStillHereConfig.COMBAT_PLAYER_MIN_WIN_CHANCE.get()) {
			return false; // boa chance de vencer: defende-se na beira
		}
		// 2 pontos de vida = 1 coração.
		float affordable = this.jnpc.getHealth() - (float) (ImStillHereConfig.RAIDS_EDGE_JUMP_MIN_HEARTS.get() * 2.0);
		Direction best = null;
		float bestDamage = UNSAFE;
		for (Direction candidate : Direction.Plane.HORIZONTAL) {
			if (!isDrop(this.jnpc, candidate, drop)) {
				continue;
			}
			float damage = this.landingDamage(candidate, danger);
			if (damage <= affordable && damage < bestDamage) {
				best = candidate;
				bestDamage = damage;
			}
		}
		if (best == null) {
			return false;
		}
		this.side = best;
		this.ticks = 0;
		this.airborne = false;
		this.healthBefore = this.jnpc.getHealth();
		this.jnpc.navigator().stop();
		ImStillHere.LOGGER.info("JNPC of {} jumps off a high edge to escape from {} ({}% chance, health {}, expected fall damage {})",
				this.jnpc.getScoreboardName(), danger.getName().getString(), Math.round(chance * 100.0), this.healthBefore, bestDamage);
		return true;
	}

	/**
	 * Um tick do pulo. Chamado pelo RaiderAvoidance antes de tudo: no meio do pulo nada mais comanda o JNPC.
	 *
	 * @return {@code true} enquanto está pulando ou caindo
	 */
	boolean tick() {
		if (this.side == null) {
			return false;
		}
		this.ticks++;
		boolean landed = this.jnpc.onGround() || this.jnpc.isInLiquid();
		this.airborne |= !landed;
		boolean finished = this.airborne ? landed : this.ticks > LEAVE_EDGE_TICKS;
		if (finished || this.ticks > MAX_JUMP_TICKS) {
			this.jnpc.navigator().stop(); // solta as "teclas"
			this.side = null;
			ImStillHere.LOGGER.info("JNPC of {} {} (health {} -> {})", this.jnpc.getScoreboardName(),
					this.airborne ? "landed after jumping off the edge" : "could not leave the edge", this.healthBefore, this.jnpc.getHealth());
			return false;
		}
		this.jnpc.navigator().face(this.side.getStepX(), this.side.getStepZ());
		// Andando, sem correr: assim cai logo ao lado da beira. No ar, solta a tecla.
		this.jnpc.setSprinting(false);
		this.jnpc.setJumping(false);
		this.jnpc.xxa = 0.0F;
		this.jnpc.zza = this.airborne ? 0.0F : 1.0F;
		return true;
	}

	/**
	 * Diz se, deste lado do JNPC, há uma queda de pelo menos {@code drop} blocos. Usado também pelo
	 * RaiderAvoidance para saber se ele está numa beira alta.
	 *
	 * @param jnpc o JNPC
	 * @param side o lado
	 * @param drop a altura da queda, em blocos
	 * @return {@code true} se há a queda
	 */
	static boolean isDrop(JnpcPlayer jnpc, Direction side, int drop) {
		BlockPos beside = jnpc.blockPosition().relative(side);
		for (int down = 0; down <= drop; down++) {
			if (isSolid(jnpc.serverLevel(), beside.below(down))) {
				return false; // parede do lado, ou chão antes da queda alta
			}
		}
		return true;
	}

	/**
	 * O maior dano que ele levaria caindo por este lado.
	 *
	 * @param side   o lado
	 * @param danger o perigo
	 * @return o dano em pontos de vida, ou {@link #UNSAFE} se o pouso não serve
	 */
	private float landingDamage(Direction side, LivingEntity danger) {
		float worst = 0.0F;
		BlockPos feet = this.jnpc.blockPosition();
		for (int column = 1; column <= LANDING_COLUMNS; column++) {
			BlockPos beside = feet.relative(side, column);
			if (column > 1 && isSolid(this.jnpc.serverLevel(), beside)) {
				break; // parede logo depois: ele não passa dela
			}
			worst = Math.max(worst, this.columnDamage(beside, danger));
		}
		return worst;
	}

	/**
	 * O dano de cair por uma coluna de blocos, conferindo se o pouso é seguro.
	 *
	 * @param top    o bloco do alto da coluna, na altura dos pés do JNPC
	 * @param danger o perigo
	 * @return o dano, ou {@link #UNSAFE}
	 */
	private float columnDamage(BlockPos top, LivingEntity danger) {
		ServerLevel level = this.jnpc.serverLevel();
		for (int down = 0; down <= MAX_DROP; down++) {
			BlockPos pos = top.below(down);
			if (level.isOutsideBuildHeight(pos) || level.getFluidState(pos).is(FluidTags.LAVA)) {
				return UNSAFE;
			}
			boolean deepWater = level.getFluidState(pos).is(FluidTags.WATER) && level.getFluidState(pos.below()).is(FluidTags.WATER);
			if (!deepWater && !isSolid(level, pos.below())) {
				continue; // ainda caindo
			}
			// Cair para mais perto do perigo (ex.: um arqueiro lá embaixo) não é fuga.
			if (Vec3.atBottomCenterOf(pos).distanceToSqr(danger.position()) < this.jnpc.distanceToSqr(danger)) {
				return UNSAFE;
			}
			if (deepWater) {
				return 0.0F;
			}
			// PathType: como o jogo classifica um lugar para os mobs andarem. WALKABLE = chão firme, sem lava,
			// fogo, cacto ou outro bloco que machuca nem em cima nem encostado.
			return WalkNodeEvaluator.getPathTypeStatic(this.jnpc.navigator().ghost(), pos) == PathType.WALKABLE ? this.fallDamage(down) : UNSAFE;
		}
		return UNSAFE;
	}

	/**
	 * O dano de uma queda neste JNPC, pelas regras do jogo: os primeiros blocos não machucam (atributo
	 * SAFE_FALL_DISTANCE, normalmente 3); Resistência e encantamentos (Peso-pena, Proteção) reduzem; a armadura
	 * não. O jogo faz a mesma conta em LivingEntity (calculateFallDamage e getDamageAfterMagicAbsorb); a segunda
	 * não pode ser chamada fora de um golpe de verdade, por isso a redução é refeita aqui.
	 *
	 * @param blocks a altura da queda
	 * @return o dano em pontos de vida
	 */
	private float fallDamage(int blocks) {
		float damage = Mth.ceil((blocks - this.jnpc.getAttributeValue(Attributes.SAFE_FALL_DISTANCE))
				* this.jnpc.getAttributeValue(Attributes.FALL_DAMAGE_MULTIPLIER));
		if (damage <= 0.0F) {
			return 0.0F;
		}
		var resistance = this.jnpc.getEffect(MobEffects.DAMAGE_RESISTANCE);
		if (resistance != null) {
			damage *= Math.max(0.0F, 1.0F - (resistance.getAmplifier() + 1) * RESISTANCE_PER_LEVEL);
		}
		DamageSource fall = this.jnpc.damageSources().fall();
		return CombatRules.getDamageAfterMagicAbsorb(damage, EnchantmentHelper.getDamageProtection(this.jnpc.serverLevel(), this.jnpc, fall));
	}

	/**
	 * Diz se um bloco segura quem anda ou cai nele.
	 *
	 * @param level a dimensão
	 * @param pos   o bloco
	 * @return {@code true} se tem corpo sólido
	 */
	private static boolean isSolid(ServerLevel level, BlockPos pos) {
		return !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
	}
}
