/*
 * CelebrateBehavior.java: a comemoração do Retorno triunfal (Fase 6, evento 9).
 *
 * O QUE O JNPC FAZ (decisões do usuário, 2026-12-11; PROXIMOS_PASSOS.md, evento 9), em
 * events.triumphant_return_pause_seconds (4 s):
 *  - para e olha para o jogador que viu a chegada (o mais perto);
 *  - dá 3 saltos, agachando no ar a cada salto, como um jogador feliz;
 *  - no primeiro salto toca o chifre (se tiver; não se gasta) e começa a soltar TODOS os foguetes que tiver,
 *    no máximo events.triumphant_return_max_rockets (6), um a cada events.rocket_interval_seconds (0,25 s,
 *    o atraso de um jogador humano; decisão de 2026-12-28; os foguetes se gastam). Sem foguetes, só o chifre; sem os dois, só a comemoração e a fala;
 *  - no fim balança o braço e diz a fala (motivo triumphant_return do jnpc_messages) aos jogadores reais a
 *    até events.triumphant_return_witness_distance blocos;
 *  - depois devolve o controle ao comportamento que o cérebro já tinha escolhido (o depósito da expedição
 *    ou a próxima tarefa do livro).
 *
 * OS ALDEÕES (pedido do usuário): os da tag im_still_here:jnpc_celebrating_villagers a até
 * events.triumphant_return_villager_radius blocos (16) comemoram junto: olham para o JNPC, saltam, fazem o
 * som de comemoração (o mesmo da raid vencida, AbstractVillager.playCelebrateSound), soltam partículas de
 * aldeão feliz e cada um pode soltar UM foguete (VILLAGER_ROCKET_CHANCE), como na comemoração de raid
 * vencida do jogo (CelebrateVillagersSurvivedRaid, conferido nos fontes da 26.1.2). Os foguetes dos aldeões
 * são CRIADOS pelo mod: exceção cosmética à regra de criar itens (decisão do usuário, 2026-12-11). Nenhum
 * efeito Herói da Vila: esse efeito só vem de uma raid de verdade, e nenhuma raid é criada.
 *
 * INTERRUPÇÃO: atacado no meio, o combate do cérebro assume o tick (JnpcBrain.tick) e este comportamento
 * para de rodar; quando ele volta, a comemoração já passou da hora e termina na hora, sem repetir nada.
 *
 * CONEXÕES: criado pelo TriumphantReturn (pacote event) por JnpcBrain.celebrate; usa o CelebrationMoves
 * (saltos, chifre e foguetes, os mesmos da comemoração do Pedido de Socorro); no fim chama TriumphantReturn.onCelebrated (registro para o Diário e linha do radar).
 */
package dev.imstillhere.ai;

import dev.imstillhere.ImStillHere;
import dev.imstillhere.config.ImStillHereConfig;
import dev.imstillhere.event.TriumphantReturn;
import dev.imstillhere.jnpc.JnpcMessages;
import dev.imstillhere.jnpc.JnpcPlayer;
import it.unimi.dsi.fastutil.ints.IntList;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.Util;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.behavior.MoveToSkySeeingSpot;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;
import org.jetbrains.annotations.Nullable;

/**
 * A comemoração do Retorno triunfal.
 */
public class CelebrateBehavior implements JnpcBehavior {

	/**
	 * TAG de tipos de entidade (data/im_still_here/tags/entity_type/jnpc_celebrating_villagers.json): quem
	 * comemora junto. Uma tag é uma lista com nome que o datapack pode mudar; aldeões de mods entram nela
	 * sem mexer no código.
	 */
	public static final TagKey<EntityType<?>> CELEBRATING_VILLAGERS = TagKey.create(Registries.ENTITY_TYPE,
			ResourceLocation.fromNamespaceAndPath(ImStillHere.MOD_ID, "jnpc_celebrating_villagers"));

	/** Chance de cada aldeão soltar um foguete (no jogo, na raid vencida, eles soltam vários ao longo do tempo). */
	private static final double VILLAGER_ROCKET_CHANCE = 0.5;

	/** Ticks entre os saltos de cada aldeão (sorteado entre os dois, para eles não pularem juntos). */
	private static final int VILLAGER_JUMP_MIN_TICKS = 8;
	private static final int VILLAGER_JUMP_MAX_TICKS = 20;

	/** O comportamento que o cérebro escolheu na chegada (devolvido no fim), ou {@code null} = parado. */
	private final @Nullable JnpcBehavior next;

	/** Quem viu a chegada (o JNPC olha para ele). */
	private final UUID witness;

	/** O que a chegada trouxe (para a fala e o Diário). */
	private final TriumphantReturn.Haul haul;

	/** {@code true} = forçado pelo comando de teste (vai para o registro). */
	private final boolean forced;

	/** Quantos ticks dura a comemoração. */
	private final int totalTicks;

	/** Relógio do mundo no começo: para saber, depois de uma luta, se a comemoração já passou da hora. */
	private long startGameTime = -1L;

	/** Ticks desde o começo (contados só quando este comportamento roda). */
	private int ticks;

	/** Os saltos, o chifre e os foguetes. */
	private final CelebrationMoves moves;

	/** Já falou. */
	private boolean spoke;

	/** Os aldeões que comemoram e o tick (da comemoração) do próximo salto de cada um. */
	private final Map<Mob, Integer> villagers = new HashMap<>();

	/** Os aldeões que ainda vão soltar o foguete deles, com o tick em que soltam. */
	private final Map<Mob, Integer> villagerRockets = new HashMap<>();

	/** Foguetes soltos pelos aldeões (para o registro). */
	private int villagerRocketsFired;

	/**
	 * Cria a comemoração.
	 *
	 * @param next    o comportamento a devolver no fim (o que o cérebro escolheu na chegada), ou {@code null}
	 * @param witness o jogador que viu a chegada
	 * @param haul    o que a chegada trouxe
	 * @param forced  {@code true} se foi forçada pelo comando de teste
	 */
	public CelebrateBehavior(@Nullable JnpcBehavior next, ServerPlayer witness, TriumphantReturn.Haul haul, boolean forced) {
		this.next = next;
		this.witness = witness.getUUID();
		this.haul = haul;
		this.forced = forced;
		this.totalTicks = (int) Math.round(ImStillHereConfig.EVENTS_TRIUMPHANT_RETURN_PAUSE_SECONDS.get() * 20.0);
		this.moves = new CelebrationMoves(this.totalTicks, ImStillHereConfig.EVENTS_TRIUMPHANT_RETURN_MAX_ROCKETS.get(), "triumphant return");
	}

	/**
	 * Um tick da comemoração: olhar, saltos agachando, chifre, foguetes, aldeões e, no fim, a fala.
	 *
	 * @param brain o cérebro do JNPC
	 */
	@Override
	public void tick(JnpcBrain brain) {
		JnpcPlayer jnpc = brain.jnpc();
		ServerLevel level = jnpc.serverLevel();
		long now = level.getGameTime();
		if (this.startGameTime < 0L) {
			this.begin(brain, level, now);
		}
		// Voltou de uma luta (ou de outra interrupção) depois da hora: termina na hora, sem repetir nada.
		if (now - this.startGameTime > this.totalTicks + CelebrationMoves.SPEECH_TICKS_BEFORE_END) {
			this.finish(brain);
			return;
		}
		this.ticks++;
		ServerPlayer seen = level.getServer().getPlayerList().getPlayer(this.witness);
		if (seen != null && seen.level() == level) {
			jnpc.lookAt(EntityAnchorArgument.Anchor.EYES, seen.getEyePosition());
		}
		this.moves.tick(jnpc, level, this.ticks);
		if (this.ticks >= CelebrationMoves.FIRST_JUMP_TICK) {
			this.tickVillagers(jnpc, level);
		}
		if (!this.spoke && this.ticks >= this.totalTicks - CelebrationMoves.SPEECH_TICKS_BEFORE_END) {
			this.spoke = true;
			jnpc.swing(InteractionHand.MAIN_HAND, true);
			this.speak(jnpc);
		}
		if (this.ticks >= this.totalTicks) {
			this.finish(brain);
		}
	}

	/**
	 * Primeiro tick: para de andar e escolhe os aldeões que comemoram.
	 *
	 * @param brain o cérebro
	 * @param level a dimensão
	 * @param now   o relógio do mundo
	 */
	private void begin(JnpcBrain brain, ServerLevel level, long now) {
		this.startGameTime = now;
		brain.navigator().stop();
		JnpcPlayer jnpc = brain.jnpc();
		int radius = ImStillHereConfig.EVENTS_TRIUMPHANT_RETURN_VILLAGER_RADIUS.get();
		if (radius <= 0) {
			return;
		}
		// getEntitiesOfClass: as entidades de um tipo (Mob) dentro de uma caixa em volta do JNPC; o filtro
		// fica com a tag, a vida e a distância de verdade (a caixa é um cubo).
		List<Mob> found = level.getEntitiesOfClass(Mob.class, jnpc.getBoundingBox().inflate(radius),
				mob -> mob.getType().is(CELEBRATING_VILLAGERS) && mob.isAlive() && mob.distanceToSqr(jnpc) <= (double) radius * radius);
		for (Mob mob : found) {
			this.villagers.put(mob, CelebrationMoves.FIRST_JUMP_TICK + jnpc.getRandom().nextInt(VILLAGER_JUMP_MAX_TICKS));
			if (jnpc.getRandom().nextDouble() < VILLAGER_ROCKET_CHANCE) {
				this.villagerRockets.put(mob, CelebrationMoves.FIRST_JUMP_TICK + jnpc.getRandom().nextInt(Math.max(1, this.totalTicks - CelebrationMoves.FIRST_JUMP_TICK)));
			}
		}
	}

	/**
	 * Os aldeões comemoram: olham para o JNPC, saltam de vez em quando, fazem o som e soltam partículas; os
	 * sorteados soltam um foguete (criado pelo mod, exceção cosmética).
	 *
	 * @param jnpc  o JNPC
	 * @param level a dimensão
	 */
	private void tickVillagers(JnpcPlayer jnpc, ServerLevel level) {
		this.villagers.keySet().removeIf(mob -> !mob.isAlive() || mob.level() != level);
		for (Map.Entry<Mob, Integer> entry : this.villagers.entrySet()) {
			Mob mob = entry.getKey();
			mob.getLookControl().setLookAt(jnpc);
			if (this.ticks < entry.getValue()) {
				continue;
			}
			// JumpControl: o "pular" de um mob; pula no próximo tick dele se estiver no chão.
			mob.getJumpControl().jump();
			if (mob instanceof AbstractVillager villager) {
				villager.playCelebrateSound();
			}
			// sendParticles: as partículas verdes de "aldeão feliz", para todos os jogadores que veem o lugar.
			level.sendParticles(ParticleTypes.HAPPY_VILLAGER, mob.getX(), mob.getY() + mob.getBbHeight() + 0.3, mob.getZ(), 4, 0.3, 0.2, 0.3,
					0.0);
			entry.setValue(this.ticks + VILLAGER_JUMP_MIN_TICKS + jnpc.getRandom().nextInt(VILLAGER_JUMP_MAX_TICKS - VILLAGER_JUMP_MIN_TICKS + 1));
		}
		List<Mob> fired = new ArrayList<>();
		for (Map.Entry<Mob, Integer> entry : this.villagerRockets.entrySet()) {
			Mob mob = entry.getKey();
			if (this.ticks < entry.getValue()) {
				continue;
			}
			fired.add(mob);
			// Como no jogo: só ao ar livre (nada acima do aldeão), senão o foguete explodiria no teto.
			if (mob.isAlive() && mob.level() == level && MoveToSkySeeingSpot.hasNoBlocksAbove(level, mob, mob.blockPosition())) {
				ItemStack firework = villagerFirework(mob);
				// 1.21.1: o foguete é criado e posto no mundo direto (a 26.1.2 tinha Projectile.spawnProjectile).
				level.addFreshEntity(new FireworkRocketEntity(level, mob, mob.getX(), mob.getEyeY(), mob.getZ(), firework));
				this.villagerRocketsFired++;
			}
		}
		fired.forEach(this.villagerRockets::remove);
	}

	/**
	 * O foguete de um aldeão, igual ao da comemoração de raid vencida do jogo (CelebrateVillagersSurvivedRaid
	 * .getFirework): cor sorteada, explosão simples, voo de 0 a 2. Criado pelo mod (exceção cosmética: o
	 * foguete explode no ar e nunca vira item no mundo).
	 *
	 * @param mob o aldeão (dá o sorteio)
	 * @return a pilha de 1 foguete
	 */
	private static ItemStack villagerFirework(Mob mob) {
		DyeColor color = Util.getRandom(DyeColor.values(), mob.getRandom());
		ItemStack rocket = new ItemStack(Items.FIREWORK_ROCKET);
		rocket.set(DataComponents.FIREWORKS, new Fireworks((byte) mob.getRandom().nextInt(3),
				List.of(new FireworkExplosion(FireworkExplosion.Shape.BURST, IntList.of(color.getFireworkColor()), IntList.of(), false, false))));
		return rocket;
	}

	/**
	 * A fala (motivo triumphant_return do jnpc_messages) para os jogadores reais perto, no formato de chat
	 * de jogador ("&lt;nome&gt; texto"), motivos triumphant_return_expedition, _stacks ou o genérico. Lacunas: {place} (o lugar da expedição ou o item das pilhas, no idioma
	 * de cada jogador) e {count}. Sem frase no datapack, o JNPC fica calado.
	 *
	 * @param jnpc o JNPC
	 */
	private void speak(JnpcPlayer jnpc) {
		// Com algo para contar, a fala do caso (expedição ou pilhas); senão (comando de teste), a genérica.
		String key = this.haul.count() <= 0 ? JnpcMessages.TRIUMPHANT_RETURN
				: this.haul.expedition() ? JnpcMessages.TRIUMPHANT_RETURN_EXPEDITION : JnpcMessages.TRIUMPHANT_RETURN_STACKS;
		String text = JnpcMessages.pick(key, jnpc.getRandom(), jnpc.getScoreboardName());
		if (text == null) {
			return;
		}
		text = text.replace(JnpcMessages.COUNT_PLACEHOLDER, Integer.toString(this.haul.count()));
		Component line = Component.literal("<" + jnpc.getScoreboardName() + "> ").append(withPlace(text, TriumphantReturn.placeName(this.haul)));
		double limit = ImStillHereConfig.EVENTS_TRIUMPHANT_RETURN_WITNESS_DISTANCE.get();
		for (ServerPlayer player : jnpc.serverLevel().players()) {
			if (!(player instanceof JnpcPlayer) && player.distanceToSqr(jnpc) <= limit * limit) {
				player.sendSystemMessage(line);
			}
		}
	}

	/**
	 * Troca cada {place} do texto pelo nome (um Component, para o item sair no idioma de cada jogador).
	 *
	 * @param text  o texto
	 * @param place o nome do lugar ou do item
	 * @return o texto montado
	 */
	private static MutableComponent withPlace(String text, Component place) {
		MutableComponent out = Component.empty();
		String[] parts = text.split(java.util.regex.Pattern.quote(JnpcMessages.PLACE_PLACEHOLDER), -1);
		for (int i = 0; i < parts.length; i++) {
			if (i > 0) {
				out.append(place);
			}
			out.append(parts[i]);
		}
		return out;
	}

	/**
	 * Fim da comemoração: levanta, solta o pulo, avisa o TriumphantReturn (registro e radar) e devolve o
	 * controle ao comportamento escolhido na chegada.
	 *
	 * @param brain o cérebro
	 */
	private void finish(JnpcBrain brain) {
		JnpcPlayer jnpc = brain.jnpc();
		this.moves.release(jnpc);
		List<String> witnesses = new ArrayList<>();
		double limit = ImStillHereConfig.EVENTS_TRIUMPHANT_RETURN_WITNESS_DISTANCE.get();
		for (ServerPlayer player : jnpc.serverLevel().players()) {
			if (!(player instanceof JnpcPlayer) && !player.isSpectator() && player.distanceToSqr(jnpc) <= limit * limit) {
				witnesses.add(player.getScoreboardName());
			}
		}
		TriumphantReturn.onCelebrated(jnpc, this.haul, this.moves.usedHorn(), this.moves.rocketsFired(), this.villagers.size(),
				this.villagerRocketsFired, witnesses, this.forced);
		brain.endCelebration(this.next);
	}

	/**
	 * Texto curto do que o JNPC está fazendo, para o /ish list e o radar.
	 *
	 * @return a descrição
	 */
	@Override
	public String describe() {
		return "comemorando a volta";
	}
}
