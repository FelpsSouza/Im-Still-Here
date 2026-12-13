/*
 * SosEvent.java: um Pedido de Socorro em andamento (Fase 6, evento 1), como DADOS.
 *
 * POR QUE COMO DADOS (decisão do usuário, 2026-12-09): o pedido nasce numa coordenada, sem nada no mundo.
 * Só quando um jogador real chega à distância de revelação (events.sos_reveal_distance) o JNPC e os
 * monstros da emboscada são criados. Assim nenhum chunk fica carregado à toa e nada aparece onde
 * ninguém pode ver.
 *
 * AS DUAS SITUAÇÕES:
 *  - A (encontro de verdade): um jogador real chegou perto do JNPC longe e o fez voltar ao mundo; o JNPC
 *    já está no mundo, no lugar dele. Os monstros nascem quando alguém chega a 48 blocos.
 *  - B (sorteada): o JNPC longe pede socorro perto de um jogador escolhido. O JNPC continua como dados no
 *    lugar dele até alguém chegar ao ponto do pedido; aí ele aparece ali (a única exceção à regra "nunca
 *    puxar o JNPC para perto de um jogador"). Depois, ele volta a ser dados no lugar de antes: por isso
 *    o pedido guarda esse lugar (restore).
 *
 * AS FASES: WAITING (só dados, esperando alguém chegar; expira em events.sos_expire_minutes) e ACTIVE
 * (emboscada no mundo: luta real). O fim tira o pedido da lista (SosEvents.end).
 *
 * Guardado na lista "sos" do EventSavedData (events.dat). Os campos que mudam durante a luta (mortos,
 * ajudantes, dano) são atualizados no próprio objeto; quem muda chama EventSavedData.setDirty().
 */
package dev.imstillhere.event;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.imstillhere.data.DangerProfile;
import dev.imstillhere.data.WorkProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Instrument;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * Um Pedido de Socorro. Classe mutável (os contadores mudam durante a luta), gravada por um codec.
 */
public final class SosEvent {

	/** As duas situações do pedido (ver o cabeçalho). */
	public enum Situation {
		/** Encontro de verdade: o JNPC já está no mundo, no lugar dele. */
		MEET,
		/** Sorteada: o pedido nasce perto de um jogador escolhido. */
		FAR
	}

	/** As fases do pedido. */
	public enum Phase {
		/** Só dados: esperando alguém chegar à distância de revelação. */
		WAITING,
		/** A emboscada está no mundo: luta real. */
		ACTIVE
	}

	/**
	 * O lugar e os dados "longe" do JNPC antes de um pedido da situação B, para ele voltar a ser dados ali
	 * depois do evento (decisão do usuário: "volta no lugar e com os dados de antes").
	 *
	 * @param farPos   o lugar longe gravado na ficha (JnpcRecord.farPos)
	 * @param position a posição exata gravada no .dat (onde o JNPC estava de pé)
	 * @param yRot     para onde ele olhava (giro horizontal)
	 * @param xRot     para onde ele olhava (giro vertical)
	 * @param danger   o perigo da área de antes (DangerProfile)
	 * @param work     o rendimento possível da área de antes (WorkProfile)
	 */
	public record Restore(GlobalPos farPos, Vec3 position, float yRot, float xRot, DangerProfile danger, WorkProfile work) {

		/** Codec: como o lugar de antes é gravado. */
		public static final Codec<Restore> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				GlobalPos.CODEC.fieldOf("far_pos").forGetter(Restore::farPos),
				Vec3.CODEC.fieldOf("position").forGetter(Restore::position),
				Codec.FLOAT.optionalFieldOf("y_rot", 0.0F).forGetter(Restore::yRot),
				Codec.FLOAT.optionalFieldOf("x_rot", 0.0F).forGetter(Restore::xRot),
				DangerProfile.CODEC.optionalFieldOf("danger", DangerProfile.UNKNOWN).forGetter(Restore::danger),
				WorkProfile.CODEC.optionalFieldOf("work", WorkProfile.NONE).forGetter(Restore::work)
		).apply(instance, Restore::new));
	}

	/**
	 * O "kit de aviso" do JNPC: o chifre e os foguetes que ele tem, anotados quando ele saiu do mundo
	 * (SosEvents.onGoFar). Serve na situação B, com o JNPC em dados: não há inventário para olhar, então
	 * os avisos usam esta anotação e contam os foguetes gastos; eles saem do inventário de verdade quando
	 * o JNPC aparece (SosEvents.consumeRockets). Com o JNPC no mundo, os avisos olham o inventário dele.
	 *
	 * <p>CHIFRE E FOGUETE "POR COMPONENTE": qualquer item com o componente de instrumento (o chifre de bode
	 * e os de outros mods) e qualquer item com o componente de fogos (o foguete do jogo e os de outros
	 * mods), sem ID de item fixo no código.
	 *
	 * @param horn    o instrumento do chifre (som e alcance), ou vazio se ele não tem
	 * @param rocket  um foguete de amostra (para o efeito ter a cara dos dele), ou vazio
	 * @param rockets quantos foguetes ele tinha ao sair do mundo
	 * @param used    quantos já foram "gastos" nos avisos com ele em dados
	 */
	public record Kit(Optional<Holder<Instrument>> horn, ItemStack rocket, int rockets, int used) {

		/** Sem chifre e sem foguetes. */
		public static final Kit NONE = new Kit(Optional.empty(), ItemStack.EMPTY, 0, 0);

		/** Codec: como o kit é gravado. O instrumento vai pelo id do registro (ex.: minecraft:ponder_goat_horn). */
		public static final Codec<Kit> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				Instrument.CODEC.optionalFieldOf("horn").forGetter(Kit::horn),
				ItemStack.OPTIONAL_CODEC.optionalFieldOf("rocket", ItemStack.EMPTY).forGetter(Kit::rocket),
				Codec.INT.optionalFieldOf("rockets", 0).forGetter(Kit::rockets),
				Codec.INT.optionalFieldOf("used", 0).forGetter(Kit::used)
		).apply(instance, Kit::new));

		/**
		 * Anota o kit do inventário do JNPC (ele está no mundo).
		 *
		 * @param jnpc o JNPC
		 * @return o kit
		 */
		public static Kit of(ServerPlayer jnpc) {
			Optional<Holder<Instrument>> horn = Optional.empty();
			ItemStack rocket = ItemStack.EMPTY;
			int rockets = 0;
			// 1.21.1: percorre o inventário pelos números dos espaços (ver EventSignals.hornOf).
			net.minecraft.world.entity.player.Inventory inventory = jnpc.getInventory();
			for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
				ItemStack stack = inventory.getItem(slot);
				Holder<Instrument> instrument = stack.get(DataComponents.INSTRUMENT);
				if (horn.isEmpty() && instrument != null) {
					horn = Optional.of(instrument);
				}
				if (stack.has(DataComponents.FIREWORKS)) {
					rockets += stack.getCount();
					if (rocket.isEmpty()) {
						rocket = stack.copyWithCount(1);
					}
				}
			}
			return new Kit(horn, rocket, rockets, 0);
		}

		/** @return quantos foguetes ainda podem ser gastos */
		public int rocketsLeft() {
			return Math.max(0, this.rockets - this.used);
		}

		/** @return o kit com mais um foguete gasto */
		public Kit withOneUsed() {
			return new Kit(this.horn, this.rocket, this.rockets, this.used + 1);
		}
	}

	/** Codec do pedido: como ele é gravado no events.dat. */
	public static final Codec<SosEvent> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			UUIDUtil.STRING_CODEC.fieldOf("jnpc").forGetter(event -> event.jnpc),
			Codec.LONG.fieldOf("session").forGetter(event -> event.session),
			Codec.STRING.xmap(Situation::valueOf, Situation::name).fieldOf("situation").forGetter(event -> event.situation),
			GlobalPos.CODEC.fieldOf("spot").forGetter(event -> event.spot),
			UUIDUtil.STRING_CODEC.optionalFieldOf("target").forGetter(event -> event.target),
			Codec.LONG.fieldOf("expires_at").forGetter(event -> event.expiresAt),
			Codec.STRING.xmap(Phase::valueOf, Phase::name).fieldOf("phase").forGetter(event -> event.phase),
			Codec.DOUBLE.optionalFieldOf("bonus_cap", 0.0).forGetter(event -> event.bonusCap),
			UUIDUtil.STRING_CODEC.listOf().optionalFieldOf("mobs", List.of()).forGetter(event -> List.copyOf(event.mobs)),
			Codec.INT.optionalFieldOf("mobs_total", 0).forGetter(event -> event.mobsTotal),
			Codec.INT.optionalFieldOf("mobs_killed", 0).forGetter(event -> event.mobsKilled),
			UUIDUtil.STRING_CODEC.listOf().optionalFieldOf("helpers", List.of()).forGetter(event -> List.copyOf(event.helpers)),
			Codec.DOUBLE.optionalFieldOf("damage_taken", 0.0).forGetter(event -> event.damageTaken),
			Codec.DOUBLE.optionalFieldOf("max_health", 20.0).forGetter(event -> event.maxHealth),
			Restore.CODEC.optionalFieldOf("restore").forGetter(event -> event.restore),
			// ATENÇÃO: o codec aceita no máximo 16 campos num grupo, e com este são 16. Um campo novo precisa
			// entrar dentro de um dos records (Restore, Kit) ou num grupo aninhado.
			Kit.CODEC.optionalFieldOf("kit", Kit.NONE).forGetter(event -> event.kit)
	).apply(instance, SosEvent::new));

	/** UUID do jogador do JNPC (o JNPC usa o mesmo UUID). */
	final UUID jnpc;
	/** O número da sessão do JNPC (createdAtMillis da ficha) em que o pedido nasceu; ver EventRules. */
	final long session;
	/** A situação (A = MEET, B = FAR). */
	final Situation situation;
	/**
	 * O ponto do pedido. Na A, onde o JNPC voltou ao mundo. Na B, um ponto sorteado perto do jogador
	 * escolhido (a altura é só um palpite: o chão é procurado na revelação, com os chunks carregados).
	 */
	GlobalPos spot;
	/** Na B, o jogador escolhido (recebe o sussurro com a direção); na A, quem encontrou o JNPC. */
	final Optional<UUID> target;
	/** Quando o pedido expira se ninguém chegar (relógio do mundo); vale na fase WAITING. */
	final long expiresAt;
	/** A fase. */
	Phase phase;
	/** O teto do bônus pela dificuldade do mundo na hora da emboscada (events.sos_bonus_*). */
	double bonusCap;
	/** Os UUIDs dos monstros da emboscada ainda no mundo. */
	final List<UUID> mobs;
	/** Quantos monstros nasceram na emboscada. */
	int mobsTotal;
	/** Quantos morreram (por qualquer um: JNPC, ajudante, lava...). */
	int mobsKilled;
	/** Os jogadores reais que acertaram algum monstro da emboscada (os ajudantes). */
	final List<UUID> helpers;
	/** O dano que o JNPC tomou durante a emboscada (para o bônus: menos dano, mais bônus). */
	double damageTaken;
	/** A vida máxima do JNPC na hora da emboscada. */
	double maxHealth;
	/** Na B, o lugar de antes (ver {@link Restore}); vazio na A. */
	final Optional<Restore> restore;
	/** O kit de aviso anotado (ver {@link Kit}); usado com o JNPC em dados. */
	Kit kit;

	/**
	 * Cria um pedido (usado pelo codec e por {@link #waiting}).
	 *
	 * @param jnpc        UUID do jogador do JNPC
	 * @param session     número da sessão
	 * @param situation   a situação
	 * @param spot        o ponto
	 * @param target      o jogador escolhido (B) ou quem encontrou (A)
	 * @param expiresAt   quando expira
	 * @param phase       a fase
	 * @param bonusCap    o teto do bônus
	 * @param mobs        os monstros no mundo
	 * @param mobsTotal   quantos nasceram
	 * @param mobsKilled  quantos morreram
	 * @param helpers     os ajudantes
	 * @param damageTaken o dano tomado pelo JNPC
	 * @param maxHealth   a vida máxima do JNPC
	 * @param restore     o lugar de antes (B)
	 * @param kit         o kit de aviso anotado
	 */
	SosEvent(UUID jnpc, long session, Situation situation, GlobalPos spot, Optional<UUID> target, long expiresAt, Phase phase,
			double bonusCap, List<UUID> mobs, int mobsTotal, int mobsKilled, List<UUID> helpers, double damageTaken, double maxHealth,
			Optional<Restore> restore, Kit kit) {
		this.jnpc = jnpc;
		this.session = session;
		this.situation = situation;
		this.spot = spot;
		this.target = target;
		this.expiresAt = expiresAt;
		this.phase = phase;
		this.bonusCap = bonusCap;
		// Cópias mutáveis: as listas lidas do arquivo podem ser imutáveis.
		this.mobs = new ArrayList<>(mobs);
		this.mobsTotal = mobsTotal;
		this.mobsKilled = mobsKilled;
		this.helpers = new ArrayList<>(helpers);
		this.damageTaken = damageTaken;
		this.maxHealth = maxHealth;
		this.restore = restore;
		this.kit = kit;
	}

	/**
	 * Um pedido novo, esperando alguém chegar.
	 *
	 * @param jnpc      UUID do jogador do JNPC
	 * @param session   número da sessão do JNPC
	 * @param situation a situação
	 * @param spot      o ponto
	 * @param target    o jogador escolhido (B) ou quem encontrou (A)
	 * @param expiresAt quando expira (relógio do mundo)
	 * @param restore   o lugar de antes (B) ou vazio (A)
	 * @param kit       o kit de aviso anotado (B) ou {@link Kit#NONE} (A: o JNPC está no mundo)
	 * @return o pedido
	 */
	static SosEvent waiting(UUID jnpc, long session, Situation situation, GlobalPos spot, Optional<UUID> target, long expiresAt,
			Optional<Restore> restore, Kit kit) {
		return new SosEvent(jnpc, session, situation, spot, target, expiresAt, Phase.WAITING, 0.0, List.of(), 0, 0, List.of(), 0.0, 20.0,
				restore, kit);
	}

	/** @return UUID do jogador do JNPC */
	public UUID jnpc() {
		return this.jnpc;
	}

	/** @return a fase atual */
	public Phase phase() {
		return this.phase;
	}

	/** @return a situação */
	public Situation situation() {
		return this.situation;
	}

	/** @return o ponto do pedido */
	public GlobalPos spot() {
		return this.spot;
	}
}
