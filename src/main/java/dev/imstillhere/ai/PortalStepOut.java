/*
 * PortalStepOut.java: tira o JNPC de dentro de um portal quando ele para ali sem querer.
 *
 * O PROBLEMA (visto no teste de 2026-12-29): muita gente constrói o portal do Nether ao lado da base. Na
 * patrulha, o JNPC às vezes parava dentro dele, o jogo o levava para o Nether depois de uns 4 segundos
 * (80 ticks) e ele perdia tempo viajando de volta para a base.
 *
 * A REGRA (decisão do usuário, 2026-12-29): o JNPC continua PODENDO atravessar portais; ele só não fica
 * parado dentro de um por acidente. Passar andando é livre. Quem vai atrás do jogador que está seguindo
 * (FollowBehavior.isGoingThroughPortal) espera a travessia normalmente.
 *
 * CONEXÕES: criado e chamado pelo JnpcBrain a cada tick; usa o FarSimulation.isSafeFeet para escolher o chão
 * e o JnpcNavigator para andar.
 *
 * LIMITES: portais que levam na hora em que são tocados (o do Fim) não dão tempo de sair. Durante uma luta
 * ou fuga, quem manda no JNPC é o combate, e esta regra espera ela acabar.
 */
package dev.imstillhere.ai;

import dev.imstillhere.ImStillHere;
import dev.imstillhere.jnpc.FarSimulation;
import dev.imstillhere.jnpc.JnpcPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Portal;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

/**
 * Saída do portal: conta há quanto tempo o JNPC está dentro de um e, passado o limite, anda para fora.
 */
final class PortalStepOut {

	/**
	 * Ticks seguidos dentro do portal até o JNPC sair (20 = 1 segundo). Quem só passa andando fica menos que
	 * isso. Precisa ser bem menor que os 80 ticks da travessia do jogo, para sobrar tempo de andar para fora.
	 */
	private static final int TICKS_BEFORE_LEAVING = 20;

	/** De quantos em quantos ticks o caminho para fora é calculado de novo, se ele ainda estiver dentro. */
	private static final int REPATH_INTERVAL_TICKS = 10;

	/** Até quantos blocos para o lado procurar um lugar fora do portal. */
	private static final int SEARCH_RADIUS = 4;

	/** Folga da caixa do corpo: encostar exatamente na borda do bloco não conta (o jogo faz o mesmo). */
	private static final double BOX_MARGIN = 1.0E-5;

	/** Há quantos ticks seguidos o corpo do JNPC encosta num bloco de portal. */
	private int ticksInside;

	/**
	 * Atualiza a contagem. Chamado pelo JnpcBrain em todo tick, mesmo quando a luta ou a fuga assumem.
	 *
	 * @param brain o cérebro do JNPC
	 */
	void update(JnpcBrain brain) {
		boolean crossingOnPurpose = brain.behavior() instanceof FollowBehavior follow && follow.isGoingThroughPortal();
		this.ticksInside = !crossingOnPurpose && touchesPortal(brain.jnpc()) ? this.ticksInside + 1 : 0;
	}

	/**
	 * Anda para fora do portal, se já passou tempo demais dentro dele. Chamado pelo JnpcBrain quando nem luta
	 * nem fuga estão no controle.
	 *
	 * @param brain o cérebro do JNPC
	 * @return {@code true} se está saindo (o tick é desta regra; a tarefa espera e continua depois)
	 */
	boolean tick(JnpcBrain brain) {
		int late = this.ticksInside - TICKS_BEFORE_LEAVING;
		if (late < 0) {
			return false;
		}
		if (late % REPATH_INTERVAL_TICKS != 0) {
			return brain.navigator().isMoving();
		}
		BlockPos outside = findOutside(brain.jnpc());
		if (outside == null || !brain.navigator().moveTo(outside, 0, false)) {
			return false; // portal cercado: a tarefa segue, e se ele atravessar a volta para casa resolve
		}
		if (late == 0) {
			ImStillHere.LOGGER.info("JNPC of {} stopped inside a portal; stepping out", brain.jnpc().getScoreboardName());
		}
		return true;
	}

	/**
	 * Diz se o corpo do JNPC encosta em algum bloco de portal. Olha os blocos inteiros tocados pela caixa do
	 * corpo, como o jogo faz para começar a contar a travessia.
	 *
	 * @param jnpc o JNPC
	 * @return {@code true} se está dentro de um portal
	 */
	private static boolean touchesPortal(JnpcPlayer jnpc) {
		AABB box = jnpc.getBoundingBox().deflate(BOX_MARGIN);
		for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ),
				BlockPos.containing(box.maxX, box.maxY, box.maxZ))) {
			if (isPortal(jnpc.serverLevel(), pos)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Procura o chão seguro mais perto que não esteja colado ao portal: colado, o corpo ainda poderia encostar
	 * nele e a contagem não pararia.
	 *
	 * @param jnpc o JNPC
	 * @return os pés no lugar achado, ou {@code null} se não houver nenhum
	 */
	private static @Nullable BlockPos findOutside(JnpcPlayer jnpc) {
		ServerLevel level = jnpc.serverLevel();
		BlockPos feet = jnpc.blockPosition();
		BlockPos best = null;
		// betweenClosed reaproveita o mesmo objeto a cada passo, por isso o immutable() ao guardar.
		for (BlockPos pos : BlockPos.betweenClosed(feet.offset(-SEARCH_RADIUS, -1, -SEARCH_RADIUS),
				feet.offset(SEARCH_RADIUS, 1, SEARCH_RADIUS))) {
			if ((best == null || pos.distSqr(feet) < best.distSqr(feet)) && level.isLoaded(pos)
					&& FarSimulation.isSafeFeet(level, pos) && !isBesidePortal(level, pos)) {
				best = pos.immutable();
			}
		}
		return best;
	}

	/**
	 * Diz se há um portal num dos quatro lados de um lugar.
	 *
	 * @param level a dimensão
	 * @param feet  o lugar dos pés
	 * @return {@code true} se há portal ao lado
	 */
	private static boolean isBesidePortal(ServerLevel level, BlockPos feet) {
		for (Direction side : Direction.Plane.HORIZONTAL) {
			if (isPortal(level, feet.relative(side))) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Diz se um bloco é um portal, pela interface {@code Portal} do jogo (vale também para os de mods), sem
	 * nenhum bloco fixo no código.
	 *
	 * @param level a dimensão
	 * @param pos   o bloco
	 * @return {@code true} se é um portal
	 */
	private static boolean isPortal(ServerLevel level, BlockPos pos) {
		return level.getBlockState(pos).getBlock() instanceof Portal;
	}
}
