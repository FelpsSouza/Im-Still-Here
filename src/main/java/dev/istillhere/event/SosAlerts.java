/*
 * SosAlerts.java: os avisos do Pedido de Socorro (Fase 6, evento 1): chifre, fogos e o sussurro no chat.
 *
 * DECISÕES DO USUÁRIO (2026-12-09, PROXIMOS_PASSOS.md, evento 1, item 9):
 *  - ponto fixo (sem trajeto): os avisos saem do lugar do pedido (do JNPC, quando ele está no mundo);
 *  - ritmo: rajadas de events.sos_alert_burst avisos (3), com events.sos_alert_interval_seconds (2 s)
 *    entre eles, e events.sos_alert_pause_seconds (15 s) de pausa entre as rajadas;
 *  - CHIFRE (não se gasta): o som do instrumento do chifre do JNPC, com o alcance dele (o chifre de bode
 *    do jogo: 256 blocos, Instruments.GOAT_HORN_RANGE_BLOCKS, conferido nos fontes da 26.1.2);
 *  - FOGOS (se gastam): um foguete do JNPC sobe do lugar. Conferido nos fontes: o foguete só é enviado
 *    aos clientes a até 64 blocos (clientTrackingRange(4) do EntityType.FIREWORK_ROCKET); por isso, para
 *    quem está mais longe (até 256 blocos), o mod toca o som de explosão distante do próprio jogo
 *    (FIREWORK_ROCKET_LARGE_BLAST_FAR), com o mesmo volume que o cliente usa (20);
 *  - com chifre e fogos, eles se alternam; sem nenhum dos dois, só o sussurro guia o jogador;
 *  - SUSSURRO: só para o jogador escolhido (ou quem encontrou), "Você escuta sons de alguém lutando pela
 *    própria vida a noroeste de onde você está...", quando o pedido nasce e a cada
 *    events.sos_whisper_seconds (60 s), com a direção atualizada, enquanto ele ainda não chegou. Textos no
 *    datapack jnpc_messages (motivos sos_whisper e sos_directions).
 *
 * O ESTADO DO RITMO (próximo aviso, avisos que faltam na rajada, próximo sussurro) fica só na memória: um
 * reinício só recomeça o ritmo.
 *
 * CONEXÕES: chamado pelo SosEvents.tick (1 vez por segundo). Gasta foguetes do inventário do JNPC quando
 * ele está no mundo; com ele em dados, conta no kit do pedido (SosEvent.Kit) e o SosEvents tira os
 * foguetes do inventário quando ele aparece.
 */
package dev.istillhere.event;

import dev.istillhere.config.IStillHereConfig;
import dev.istillhere.data.EventSavedData;
import dev.istillhere.jnpc.JnpcMessages;
import dev.istillhere.jnpc.JnpcPlayer;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.Instrument;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.InstrumentComponent;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Os avisos do Pedido de Socorro. Só métodos estáticos.
 */
public final class SosAlerts {

	/** Até onde o foguete de verdade chega aos clientes (clientTrackingRange(4) = 4 chunks = 64 blocos). */
	private static final double ROCKET_TRACKING_BLOCKS = 64.0;

	/** Até onde o som distante dos fogos é tocado (o mesmo alcance do chifre de bode). */
	private static final double FAR_BLAST_RANGE = 256.0;

	/**
	 * Volume do som distante: o cliente do jogo toca a explosão distante com volume 20 (o alcance de um
	 * som é 16 x volume blocos), conferido no FireworkRocketEntity da 26.1.2.
	 */
	private static final float FAR_BLAST_VOLUME = 20.0F;

	/** Altura (blocos) acima dos pés de onde sai o som e o foguete. */
	private static final double ALERT_HEIGHT = 1.5;

	/**
	 * O ritmo de um pedido, só na memória.
	 *
	 * @param nextAlert   tick do servidor do próximo aviso
	 * @param burstLeft   avisos que faltam na rajada
	 * @param nextWhisper tick do servidor do próximo sussurro
	 * @param lastHorn    {@code true} se o último aviso foi o chifre (para alternar com os fogos)
	 */
	private record Rhythm(long nextAlert, int burstLeft, long nextWhisper, boolean lastHorn) {
	}

	/** O ritmo de cada pedido, por UUID do jogador do JNPC. */
	private static final Map<UUID, Rhythm> RHYTHMS = new HashMap<>();

	/** Só métodos estáticos. */
	private SosAlerts() {
	}

	/**
	 * Avisos de um pedido neste segundo (rajada e sussurro). Chamado pelo SosEvents.tick.
	 *
	 * @param server o servidor
	 * @param event  o pedido (WAITING ou ACTIVE)
	 */
	static void tick(MinecraftServer server, SosEvent event) {
		ServerLevel level = server.getLevel(event.spot.dimension());
		if (level == null) {
			return;
		}
		JnpcPlayer jnpc = server.getPlayerList().getPlayer(event.jnpc) instanceof JnpcPlayer live ? live : null;
		// De onde saem os avisos: o JNPC, se está no mundo; senão o ponto do pedido.
		Vec3 source = jnpc != null ? jnpc.position() : Vec3.atBottomCenterOf(event.spot.pos());
		long now = server.getTickCount();
		Rhythm rhythm = RHYTHMS.computeIfAbsent(event.jnpc, unused -> new Rhythm(now, IStillHereConfig.EVENTS_SOS_ALERT_BURST.get(), now, false));

		// Sussurro: só antes de o jogador chegar (WAITING).
		long nextWhisper = rhythm.nextWhisper();
		if (event.phase == SosEvent.Phase.WAITING && now >= nextWhisper) {
			whisper(server, event, source);
			nextWhisper = now + IStillHereConfig.ticks(IStillHereConfig.EVENTS_SOS_WHISPER_SECONDS);
		}

		long nextAlert = rhythm.nextAlert();
		int burstLeft = rhythm.burstLeft();
		boolean lastHorn = rhythm.lastHorn();
		if (now >= nextAlert) {
			Boolean usedHorn = alert(server, level, event, jnpc, source, lastHorn);
			if (usedHorn != null) {
				lastHorn = usedHorn;
			}
			burstLeft--;
			if (burstLeft > 0) {
				nextAlert = now + IStillHereConfig.ticks(IStillHereConfig.EVENTS_SOS_ALERT_INTERVAL_SECONDS);
			} else {
				burstLeft = IStillHereConfig.EVENTS_SOS_ALERT_BURST.get();
				nextAlert = now + IStillHereConfig.ticks(IStillHereConfig.EVENTS_SOS_ALERT_PAUSE_SECONDS);
			}
		}
		RHYTHMS.put(event.jnpc, new Rhythm(nextAlert, burstLeft, nextWhisper, lastHorn));
	}

	/**
	 * Esquece o ritmo dos pedidos que acabaram. Chamado pelo SosEvents.tick depois de conferir todos.
	 *
	 * @param data os dados dos eventos
	 */
	static void forgetEnded(EventSavedData data) {
		RHYTHMS.keySet().removeIf(jnpc -> data.sosOf(jnpc).isEmpty());
	}

	/**
	 * Um aviso: chifre ou foguete (alternando quando há os dois).
	 *
	 * @param server   o servidor
	 * @param level    a dimensão
	 * @param event    o pedido
	 * @param jnpc     o JNPC, se está no mundo
	 * @param source   de onde sai o aviso
	 * @param lastHorn {@code true} se o último aviso foi o chifre
	 * @return {@code true} = tocou o chifre, {@code false} = soltou um foguete, {@code null} = nenhum dos dois
	 */
	private static @Nullable Boolean alert(MinecraftServer server, ServerLevel level, SosEvent event, @Nullable JnpcPlayer jnpc, Vec3 source,
			boolean lastHorn) {
		Holder<Instrument> horn = jnpc != null ? hornOf(jnpc) : event.kit.horn().orElse(null);
		boolean hasRocket = jnpc != null ? rocketSlot(jnpc) >= 0 : event.kit.rocketsLeft() > 0;
		if (horn != null && (!hasRocket || !lastHorn)) {
			playHorn(level, jnpc, source, horn.value());
			return true;
		}
		if (hasRocket) {
			launchRocket(server, level, event, jnpc, source);
			return false;
		}
		return null;
	}

	/**
	 * Toca o chifre, como o jogo faz (InstrumentItem.play): o som do instrumento com volume = alcance / 16.
	 *
	 * @param level      a dimensão
	 * @param jnpc       o JNPC, se está no mundo (o som "sai" dele e ele faz a animação de tocar)
	 * @param source     de onde sai o som
	 * @param instrument o instrumento
	 */
	private static void playHorn(ServerLevel level, @Nullable JnpcPlayer jnpc, Vec3 source, Instrument instrument) {
		float volume = instrument.range() / 16.0F;
		level.playSound(null, source.x, source.y + ALERT_HEIGHT, source.z, instrument.soundEvent().value(), SoundSource.RECORDS, volume, 1.0F);
		if (jnpc != null) {
			jnpc.swing(InteractionHand.MAIN_HAND, true);
			// O mesmo aviso de "jogo" que o chifre de verdade dá (sensores de sculk percebem).
			level.gameEvent(GameEvent.INSTRUMENT_PLAY, source, GameEvent.Context.of(jnpc));
		}
	}

	/**
	 * Solta um foguete do JNPC: o de verdade sobe do lugar (visto a até 64 blocos) e quem está mais longe
	 * ouve o som de explosão distante. O foguete é gasto: do inventário, com o JNPC no mundo; senão, contado
	 * no kit do pedido.
	 *
	 * @param server o servidor
	 * @param level  a dimensão
	 * @param event  o pedido
	 * @param jnpc   o JNPC, se está no mundo
	 * @param source de onde sai o foguete
	 */
	private static void launchRocket(MinecraftServer server, ServerLevel level, SosEvent event, @Nullable JnpcPlayer jnpc, Vec3 source) {
		ItemStack rocket;
		if (jnpc != null) {
			int slot = rocketSlot(jnpc);
			// split(1): tira 1 foguete da pilha do inventário (a pilha diminui; nada é criado).
			rocket = jnpc.getInventory().getItem(slot).split(1);
		} else {
			rocket = event.kit.rocket().copyWithCount(1);
			event.kit = event.kit.withOneUsed();
			EventSavedData.get(server).setDirty();
		}
		// O foguete de verdade só se o chunk está carregado (alguém perto); longe, só o som distante.
		if (level.getChunkSource().getChunkNow((int) Math.floor(source.x) >> 4, (int) Math.floor(source.z) >> 4) != null) {
			level.addFreshEntity(new FireworkRocketEntity(level, source.x, source.y + ALERT_HEIGHT, source.z, rocket));
		}
		Holder<net.minecraft.sounds.SoundEvent> blast = BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SoundEvents.FIREWORK_ROCKET_LARGE_BLAST_FAR);
		for (ServerPlayer player : level.players()) {
			double distance = player.position().distanceTo(source);
			if (player instanceof JnpcPlayer || distance <= ROCKET_TRACKING_BLOCKS || distance > FAR_BLAST_RANGE) {
				continue;
			}
			player.connection.send(new ClientboundSoundPacket(blast, SoundSource.AMBIENT, source.x, source.y + ALERT_HEIGHT + 20.0, source.z,
					FAR_BLAST_VOLUME, 0.95F + level.getRandom().nextFloat() * 0.1F, level.getRandom().nextLong()));
		}
	}

	/**
	 * Manda o sussurro com a direção ao jogador escolhido (ou a quem encontrou o JNPC).
	 *
	 * @param server o servidor
	 * @param event  o pedido
	 * @param source onde está o pedido
	 */
	private static void whisper(MinecraftServer server, SosEvent event, Vec3 source) {
		ServerPlayer player = event.target.map(id -> server.getPlayerList().getPlayer(id)).orElse(null);
		if (player == null || player instanceof JnpcPlayer || !player.level().dimension().equals(event.spot.dimension())
				|| player.position().distanceTo(source) <= SosEvents.revealDistance(server)) {
			return; // offline, em outra dimensão ou já chegou
		}
		String text = JnpcMessages.pick(JnpcMessages.SOS_WHISPER, player.getRandom(), player.getPlainTextName());
		if (text == null) {
			return; // o host tirou as frases: sem sussurro
		}
		text = text.replace(JnpcMessages.DIRECTION_PLACEHOLDER, direction(player.position(), source));
		player.sendSystemMessage(Component.literal(text).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
	}

	/**
	 * A direção (8 pontos) de um ponto para outro, no texto do datapack (motivo sos_directions, na ordem:
	 * norte, nordeste, leste, sudeste, sul, sudoeste, oeste, noroeste). No Minecraft o norte é -Z e o leste +X.
	 *
	 * @param from de onde (o jogador)
	 * @param to   para onde (o pedido)
	 * @return o nome da direção
	 */
	static String direction(Vec3 from, Vec3 to) {
		double dx = to.x - from.x;
		double dz = to.z - from.z;
		// Ângulo a partir do norte, no sentido horário: atan2(leste, norte).
		double degrees = Math.toDegrees(Math.atan2(dx, -dz));
		int index = Math.floorMod((int) Math.round(degrees / 45.0), 8);
		List<String> names = JnpcMessages.list(JnpcMessages.SOS_DIRECTIONS);
		return names.size() == 8 ? names.get(index) : DEFAULT_DIRECTIONS[index];
	}

	/** Direções usadas se o datapack não tiver as 8 (o host apagou ou escreveu outra quantidade). */
	private static final String[] DEFAULT_DIRECTIONS = {"norte", "nordeste", "leste", "sudeste", "sul", "sudoeste", "oeste", "noroeste"};

	/**
	 * O instrumento do primeiro chifre no inventário do JNPC (qualquer item com o componente de instrumento).
	 *
	 * @param jnpc o JNPC
	 * @return o instrumento, ou {@code null}
	 */
	private static @Nullable Holder<Instrument> hornOf(JnpcPlayer jnpc) {
		for (ItemStack stack : jnpc.getInventory()) {
			InstrumentComponent instrument = stack.get(DataComponents.INSTRUMENT);
			if (instrument != null) {
				return instrument.instrument();
			}
		}
		return null;
	}

	/**
	 * O espaço do inventário com um foguete (qualquer item com o componente de fogos).
	 *
	 * @param jnpc o JNPC
	 * @return o número do espaço, ou -1
	 */
	private static int rocketSlot(JnpcPlayer jnpc) {
		for (int i = 0; i < jnpc.getInventory().getContainerSize(); i++) {
			if (jnpc.getInventory().getItem(i).has(DataComponents.FIREWORKS)) {
				return i;
			}
		}
		return -1;
	}

	/**
	 * Tira do inventário do JNPC os foguetes gastos enquanto ele era dados (situação B). Chamado quando ele
	 * aparece no ponto do pedido. Se ele tiver menos que o contado (o jogador não pode mexer no inventário
	 * do JNPC, mas um mod poderia), tira o que houver: nunca fica negativo, nada é criado.
	 *
	 * @param jnpc  o JNPC (no mundo)
	 * @param count quantos foguetes tirar
	 */
	static void consumeRockets(JnpcPlayer jnpc, int count) {
		int left = count;
		while (left > 0) {
			int slot = rocketSlot(jnpc);
			if (slot < 0) {
				return;
			}
			ItemStack stack = jnpc.getInventory().getItem(slot);
			int take = Math.min(left, stack.getCount());
			stack.shrink(take);
			left -= take;
		}
	}
}
