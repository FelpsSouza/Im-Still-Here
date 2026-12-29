/*
 * EventSignals.java: os sinais que o JNPC dá nos eventos da Fase 6: tocar o chifre e soltar foguetes.
 *
 * Nasceu no Pedido de Socorro (evento 1, SosAlerts) e foi separado no evento 9 (Retorno triunfal), que
 * usa os mesmos sinais para comemorar a chegada à base. Assim os dois eventos tocam o chifre e soltam o
 * foguete do mesmo jeito, e uma correção vale para os dois.
 *
 * O QUE FOI CONFERIDO NOS FONTES DA 26.1.2:
 *  - o chifre do jogo (InstrumentItem.play) toca o som do instrumento com volume = alcance / 16 (o
 *    chifre de bode: 256 blocos, Instruments.GOAT_HORN_RANGE_BLOCKS) e emite o GameEvent INSTRUMENT_PLAY;
 *  - o foguete só é enviado aos clientes a até 64 blocos (clientTrackingRange(4) do
 *    EntityType.FIREWORK_ROCKET); quem está mais longe ouve, pelo mod, o som de explosão distante do
 *    próprio jogo (FIREWORK_ROCKET_LARGE_BLAST_FAR), com o volume que o cliente usa (20).
 *
 * ITENS: o chifre nunca se gasta; o foguete se gasta (quem chama tira 1 do inventário do JNPC com
 * split(1) e passa a pilha de 1 para fireRocket). O mod não cria chifre nem foguete para o JNPC.
 *
 * CONEXÕES: usado pelo SosAlerts (evento 1) e pelo CelebrationMoves (as comemorações dos eventos 1 e 9); o
 * JnpcManager anota o summary no log quando o JNPC entra e sai do mundo.
 */
package dev.imstillhere.event;

import dev.imstillhere.ImStillHere;
import dev.imstillhere.jnpc.JnpcPlayer;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.Instrument;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Chifre e foguetes dos eventos. Só métodos estáticos.
 */
public final class EventSignals {

	/** Até onde o foguete de verdade chega aos clientes (clientTrackingRange(4) = 4 chunks = 64 blocos). */
	public static final double ROCKET_TRACKING_BLOCKS = 64.0;

	/** Até onde o som distante dos fogos é tocado (o mesmo alcance do chifre de bode). */
	public static final double FAR_BLAST_RANGE = 256.0;

	/**
	 * Volume do som distante: o cliente do jogo toca a explosão distante com volume 20 (o alcance de um
	 * som é 16 x volume blocos), conferido no FireworkRocketEntity da 26.1.2.
	 */
	private static final float FAR_BLAST_VOLUME = 20.0F;

	/** Só métodos estáticos. */
	private EventSignals() {
	}

	/**
	 * Toca o chifre, como o jogo faz (InstrumentItem.play): o som do instrumento com volume = alcance / 16.
	 *
	 * @param level      a dimensão
	 * @param jnpc       o JNPC, se está no mundo (ele faz a animação de tocar e o sculk percebe)
	 * @param source     de onde sai o som
	 * @param instrument o instrumento
	 */
	public static void playHorn(ServerLevel level, @Nullable JnpcPlayer jnpc, Vec3 source, Instrument instrument) {
		float volume = instrument.range() / 16.0F;
		level.playSound(null, source.x, source.y, source.z, instrument.soundEvent().value(), SoundSource.RECORDS, volume, 1.0F);
		if (jnpc != null) {
			jnpc.swing(InteractionHand.MAIN_HAND, true);
			// O mesmo aviso de "jogo" que o chifre de verdade dá (sensores de sculk percebem).
			level.gameEvent(GameEvent.INSTRUMENT_PLAY, source, GameEvent.Context.of(jnpc));
		}
	}

	/**
	 * Faz um foguete subir: o de verdade, se o chunk do lugar está carregado (visto a até 64 blocos), e o
	 * som de explosão distante para os jogadores reais entre 64 e 256 blocos.
	 *
	 * <p>ARMADILHA: a pilha recebida já deve ter sido TIRADA do inventário do JNPC (o foguete se gasta);
	 * este método não confere nem tira nada.
	 *
	 * @param level  a dimensão
	 * @param source de onde sai o foguete
	 * @param rocket a pilha de 1 foguete (com os efeitos dele)
	 * @param blastHeight quantos blocos acima do lugar o som distante parece explodir
	 */
	public static void fireRocket(ServerLevel level, Vec3 source, ItemStack rocket, double blastHeight) {
		// O foguete de verdade só se o chunk está carregado (alguém perto); longe, só o som distante.
		if (level.getChunkSource().getChunkNow((int) Math.floor(source.x) >> 4, (int) Math.floor(source.z) >> 4) != null) {
			level.addFreshEntity(new FireworkRocketEntity(level, source.x, source.y, source.z, rocket));
		}
		Holder<net.minecraft.sounds.SoundEvent> blast = BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SoundEvents.FIREWORK_ROCKET_LARGE_BLAST_FAR);
		for (ServerPlayer player : level.players()) {
			double distance = player.position().distanceTo(source);
			if (player instanceof JnpcPlayer || distance <= ROCKET_TRACKING_BLOCKS || distance > FAR_BLAST_RANGE) {
				continue;
			}
			player.connection.send(new ClientboundSoundPacket(blast, SoundSource.AMBIENT, source.x, source.y + blastHeight, source.z,
					FAR_BLAST_VOLUME, 0.95F + level.getRandom().nextFloat() * 0.1F, level.getRandom().nextLong()));
		}
	}

	/**
	 * O instrumento do primeiro chifre no inventário do JNPC (qualquer item com o componente de instrumento,
	 * também chifres de mods).
	 *
	 * @param jnpc o JNPC
	 * @return o instrumento, ou {@code null}
	 */
	public static @Nullable Holder<Instrument> hornOf(JnpcPlayer jnpc) {
		// 1.21.1: o Inventory não é "percorrível" com for (a 26.1.2 era); percorre-se pelos números dos espaços
		// (todos: principal, armadura e mão secundária). O componente INSTRUMENT já guarda o instrumento.
		net.minecraft.world.entity.player.Inventory inventory = jnpc.getInventory();
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			Holder<Instrument> instrument = inventory.getItem(slot).get(DataComponents.INSTRUMENT);
			if (instrument != null) {
				return instrument;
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
	public static int rocketSlot(JnpcPlayer jnpc) {
		for (int i = 0; i < jnpc.getInventory().getContainerSize(); i++) {
			if (jnpc.getInventory().getItem(i).has(DataComponents.FIREWORKS)) {
				return i;
			}
		}
		return -1;
	}

	/**
	 * Tira 1 foguete do inventário do JNPC (o foguete se gasta) e anota no log quem gastou e quantos sobram.
	 *
	 * <p>O log existe por causa de um achado do evento 9 (2026-12-11): 4 foguetes sumiram uma vez entre o
	 * logout e a chegada, sem causa conhecida. Com cada gasto anotado aqui e a contagem anotada quando o JNPC
	 * entra e sai do mundo (JnpcManager, {@link #summary}), o log mostra em que trecho um foguete faltou.
	 *
	 * @param jnpc   o JNPC
	 * @param reason para que o foguete foi gasto (texto do log, em inglês)
	 * @return a pilha de 1 foguete tirada, ou {@code null} se ele não tem foguetes
	 */
	public static @Nullable ItemStack takeRocket(JnpcPlayer jnpc, String reason) {
		int slot = rocketSlot(jnpc);
		if (slot < 0) {
			return null;
		}
		// split(1): tira 1 foguete da pilha do inventário (a pilha diminui; nada é criado).
		ItemStack rocket = jnpc.getInventory().getItem(slot).split(1);
		logRocketsSpent(jnpc, 1, reason);
		return rocket;
	}

	/**
	 * Anota no log que o JNPC gastou foguetes. Chamado depois de eles saírem do inventário.
	 *
	 * @param jnpc   o JNPC
	 * @param count  quantos
	 * @param reason para quê
	 */
	static void logRocketsSpent(JnpcPlayer jnpc, int count, String reason) {
		ImStillHere.LOGGER.info("JNPC of {} spent {} firework rocket(s) ({}); {} left", jnpc.getScoreboardName(), count, reason,
				SosEvent.Kit.of(jnpc).rockets());
	}

	/**
	 * O chifre e os foguetes que o JNPC tem agora, num texto curto para o log (ex.: "horn=yes rockets=4").
	 *
	 * @param jnpc o JNPC
	 * @return o texto
	 */
	public static String summary(ServerPlayer jnpc) {
		SosEvent.Kit kit = SosEvent.Kit.of(jnpc);
		return "horn=" + (kit.horn().isPresent() ? "yes" : "no") + " rockets=" + kit.rockets();
	}
}
