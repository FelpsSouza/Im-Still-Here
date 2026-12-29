/*
 * CombatEvents.java: o dano que o JNPC leva (eventos do NeoForge).
 *
 * Regra: o JNPC leva dano normal, inclusive de queda. Um golpe que o mataria é anulado e vira a MORTE
 * do JNPC (Fase 4, etapa 5): a punição é aplicada pelo mod (JnpcDeath) e ele sai do servidor, sem
 * morrer "pelo jogo" (que soltaria o inventário ou criaria uma lápide).
 *
 * O CAMINHO DO DANO NO NEOFORGE (LivingEntity.actuallyHurt, 26.1.2):
 *  1. o jogo calcula as reduções de armadura e encantamentos;
 *  2. dispara LivingDamageEvent.Pre com o dano final (antes dos corações dourados de absorção);
 *  3. tira o dano da absorção e depois da vida;
 *  4. de volta em hurtServer, se a vida chegou a 0, o JNPC morreria; depois dispara
 *     LivingDamageEvent.Post.
 * Por isso o "golpe que mataria" é pego no passo 2: ali ainda dá para zerar o dano. Um totem da
 * imortalidade no inventário nunca é gasto, porque o golpe nem chega a "matar".
 *
 * Também aqui: a rede de segurança contra raid (onEffectApplicable) e o reforço do olhar para os pés
 * do homem do Fim (onEnderManAnger; o principal fica no GazeGuard).
 *
 * CONEXÕES: registrado em ImStillHere; avisa o JnpcBrain (onLethalHit e onHurtBy).
 */
package dev.imstillhere.ai;

import dev.imstillhere.ImStillHere;
import dev.imstillhere.jnpc.JnpcManager;
import dev.imstillhere.jnpc.JnpcPlayer;
import dev.imstillhere.config.ImStillHereConfig;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.event.entity.living.EnderManAngerEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;

/**
 * Ouvintes de eventos de dano. Só métodos estáticos.
 */
public final class CombatEvents {

	/** Classe só de métodos estáticos: ninguém cria um objeto dela. */
	private CombatEvents() {
	}

	/**
	 * Antes de o dano ser aplicado: se ele mataria o JNPC, vira zero e o JNPC morre (etapa 5).
	 *
	 * <p>"Mataria" = dano maior ou igual a vida + absorção. Vale para qualquer fonte: mob, queda, lava,
	 * vazio abaixo do mundo e até /kill (para tirar um JNPC do mundo, use /ish clear).
	 *
	 * @param event evento do NeoForge, com a entidade e o dano
	 */
	public static void onLivingDamagePre(LivingDamageEvent.Pre event) {
		if (!(event.getEntity() instanceof JnpcPlayer jnpc)) {
			return;
		}
		if (event.getNewDamage() < jnpc.getHealth() + jnpc.getAbsorptionAmount()) {
			return; // não mata: dano normal
		}
		event.setNewDamage(0.0F);
		// Quem matou: o nome da entidade culpada (mob, jogador), ou o tipo do dano (queda, lava...).
		String killer = event.getSource().getEntity() != null
				? event.getSource().getEntity().getName().getString()
				: event.getSource().type().msgId();
		JnpcBrain brain = jnpc.brain();
		if (brain != null) {
			brain.onLethalHit(killer);
		} else {
			JnpcManager.requestDeath(jnpc, killer); // ainda sem cérebro (não deveria acontecer)
		}
	}

	/**
	 * Depois do dano: avisa o combate de quem machucou o JNPC (autodefesa) e anota os golpes, dados e
	 * levados, no log do radar.
	 *
	 * <p>{@code getEntity()} da fonte de dano é o "culpado": quem bateu, ou quem atirou a flecha
	 * (a flecha em si é a {@code getDirectEntity()}).
	 *
	 * @param event evento do NeoForge, com a entidade e a fonte do dano
	 */
	public static void onLivingDamagePost(LivingDamageEvent.Post event) {
		// Log do radar (ActivityLog): golpe dado por um JNPC. Golpes seguidos no mesmo tipo de mob viram
		// uma linha só, com a contagem.
		if (event.getSource().getEntity() instanceof JnpcPlayer hitter && event.getEntity() != hitter) {
			dev.imstillhere.jnpc.ActivityLog.add(hitter.getUUID(), "hit:" + event.getEntity().getType().builtInRegistryHolder().getRegisteredName(),
					"atacou " + logName(event.getEntity()));
		}
		if (!(event.getEntity() instanceof JnpcPlayer jnpc) || jnpc.brain() == null) {
			return;
		}
		// Log do radar: golpe levado (de um mob, ou do ambiente: queda, lava, fome...).
		String from = event.getSource().getEntity() != null ? logName(event.getSource().getEntity())
				: event.getSource().type().msgId();
		dev.imstillhere.jnpc.ActivityLog.add(jnpc.getUUID(), "hurt:" + from, "levou dano de " + from);
		if (event.getSource().getEntity() instanceof LivingEntity attacker && attacker != jnpc) {
			jnpc.brain().onHurtBy(attacker);
		}
	}

	/**
	 * Antes de um efeito ser aplicado: recusa o Presságio de Raid no JNPC.
	 *
	 * <p>Rede de segurança do Mau Presságio. O JNPC evita vilas enquanto tem o efeito
	 * (RaiderAvoidance), mas se mesmo assim ficar dentro de uma (ex.: empurrado), o jogo tentaria
	 * trocar o Mau Presságio pelo Presságio de Raid, que começa a raid. Recusado aqui, a raid não
	 * acontece. Efeito colateral: nesse caso raro o jogo também tira o Mau Presságio.
	 *
	 * @param event evento do NeoForge, com a entidade e o efeito
	 */
	public static void onEffectApplicable(MobEffectEvent.Applicable event) {
		if (event.getEntity() instanceof JnpcPlayer jnpc && event.getEffectInstance().is(MobEffects.RAID_OMEN)) {
			event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
			ImStillHere.LOGGER.info("Blocked Raid Omen on the JNPC of {}: no raids while the owner is offline", jnpc.getScoreboardName());
		}
	}

	/**
	 * Quando um homem do Fim confere se um JNPC o encara (Fase 5, pedido do usuário em 2026-12-08): se o
	 * JNPC o encara mesmo e a chance de vencê-lo é baixa, desvia o olhar para os pés do mob na hora.
	 *
	 * <p>COMO O JOGO FAZ: o homem do Fim fica bravo com o jogador que olha direto para a cabeça dele. A
	 * cada checagem, o NeoForge dispara o {@code EnderManAngerEvent}. O evento NÃO é cancelado (correção
	 * do usuário: o JNPC só evita provocar; o mob sempre pode ficar bravo). Mas o mob só fica bravo se o
	 * olhar continuar por alguns ticks, e o JNPC já terá desviado. Na maior parte das vezes o GazeGuard
	 * desvia o olhar antes de o evento chegar a disparar; este é o reforço.
	 *
	 * <p>ARMADILHA (correção de 2026-12-28): o evento dispara ANTES de o jogo conferir o olhar, para todo homem
	 * do Fim a até 64 blocos, mesmo atrás de paredes ou numa caverna. Por isso a conferência é nossa
	 * (GazeGuard.isStaringAt). Sem ela, o JNPC parado ficava virado para os pés de um mob que ele nem via, em
	 * geral encarando o chão (andando, o navegador endireitava a cabeça a cada tick).
	 *
	 * @param event evento do NeoForge, com o homem do Fim e o jogador conferido
	 */
	public static void onEnderManAnger(EnderManAngerEvent event) {
		if (!(event.getPlayer() instanceof JnpcPlayer jnpc)) {
			return;
		}
		double minimum = ImStillHereConfig.COMBAT_ENDERMAN_MIN_WIN_CHANCE.get();
		if (minimum > 0.0 && GazeGuard.isStaringAt(jnpc, event.getEntity()) && GazeGuard.endermanWinChance(jnpc, event.getEntity()) < minimum) {
			GazeGuard.lookAtFeet(jnpc, event.getEntity());
		}
	}

	/**
	 * Nome de uma entidade para o log do radar. Jogadores (e outros JNPCs) viram "um jogador": o radar
	 * pode estar com os nomes escondidos (radar.show_names), e o log não pode revelá-los.
	 *
	 * @param entity a entidade
	 * @return o nome
	 */
	private static String logName(net.minecraft.world.entity.Entity entity) {
		return entity instanceof net.minecraft.world.entity.player.Player ? "um jogador" : entity.getName().getString();
	}

	/**
	 * Golpe em área da espada (o "sweep" do jogo, que fere também quem está ao lado do alvo): o JNPC só o usa se
	 * todos em volta forem inimigos. Com alguém que ele não deve ferir no caminho (o jogador seguido, um aldeão,
	 * um pet, um animal, um neutro calmo...), o golpe sai normal, só no alvo.
	 *
	 * @param event o ataque; mudar "sweeping" liga ou desliga o golpe em área
	 */
	public static void onSweepAttack(net.neoforged.neoforge.event.entity.player.SweepAttackEvent event) {
		if (!event.isSweeping() || !(event.getEntity() instanceof JnpcPlayer jnpc)) {
			return;
		}
		net.minecraft.world.phys.AABB area = jnpc.getWeaponItem().getSweepHitBox(jnpc, event.getTarget());
		boolean bystander = !jnpc.level().getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, area,
				other -> other != jnpc && other != event.getTarget() && !CombatTargets.isInvader(other, jnpc)).isEmpty();
		if (bystander) {
			event.setSweeping(false);
		}
	}
}
