/*
 * StatusViewer.java: o "Debug Status Viewer" (ferramenta de debug, pedido do usuário em 2026-12-09).
 *
 * O QUE FAZ: com /ish debug status ligado, quem digitou passa a ver, acima do nick de cada JNPC
 * que está no mundo, algumas linhas de texto:
 *   Bob                                 (o nick, branco; ver ARMADILHA abaixo)
 *   ❤ Vida 18,0/20                      (vermelho)
 *   Fome 15/20 · Saciedade 4,0          (laranja)
 *   Ação: patrulhando (raio 8)          (a mesma descrição do /ish list e do radar)
 *   Chance de vencer Zumbi: 87%         (só quando ele luta ou caça; a mesma conta das lutas longe)
 *
 * COMO FUNCIONA (o truque): o texto é um "Text Display", um tipo de entidade do Minecraft que só mostra
 * texto. Mas a entidade NÃO é criada no mundo: o servidor só manda para o cliente de quem ligou o viewer os
 * pacotes de rede que um Text Display mandaria ("nasceu uma entidade aqui", "o texto dela é este", "ela está
 * montada no JNPC"). O cliente acredita e desenha. Por isso:
 *   - nada é gravado no mundo e nada sobra depois de um crash ou de um reinício;
 *   - nenhum outro jogador vê o texto, só quem ligou;
 *   - mods de proteção (claims, logs) não enxergam nada, porque não há entidade de verdade.
 *
 * PACOTE DE REDE: uma mensagem do servidor para o cliente (ou o contrário). O cliente do Minecraft só sabe
 * das entidades pelos pacotes que recebe; ele não tem como conferir se ela existe no servidor.
 *
 * "MONTADA" (passageiro): a entidade de texto vai como passageira do JNPC, igual a um jogador num cavalo.
 * Assim o cliente a move junto com a cabeça do JNPC sem o servidor mandar a posição a cada tick.
 *
 * ARMADILHA (conferida nos fontes do cliente da 26.1.2, LivingEntityRenderer.shouldShowName): o jogo NÃO
 * desenha o nick de uma entidade que carrega um passageiro ("!entity.isVehicle()"). Com o texto montado, o
 * nick do JNPC some para quem ligou o viewer. Por isso o próprio viewer escreve o nick na primeira linha, no
 * lugar onde o jogo o desenharia. Desligado o viewer, o passageiro some e o nick volta.
 *
 * QUANDO OS PACOTES SAEM:
 *   - ao ligar o viewer: para cada JNPC que o cliente já está vendo;
 *   - quando o cliente começa a ver um JNPC (evento StartTracking do NeoForge: o JNPC chegou perto, nasceu,
 *     mudou de dimensão...): cria o texto dele;
 *   - quando o cliente deixa de ver o JNPC (evento StopTracking): apaga o texto dele;
 *   - a cada REFRESH_TICKS: o texto novo (só se mudou) e de novo o "está montado", que outro pacote do jogo
 *     poderia ter desfeito (ex.: o JNPC entrou num barco).
 *
 * O QUE NÃO É SALVO: a lista de quem ligou fica só na memória; some ao sair do servidor ou ao desligá-lo.
 *
 * CONEXÕES: ligado e desligado pelo ImStillHereCommand (/ish debug status); eventos registrados em
 * ImStillHere; lê o JnpcBrain (ação), o JnpcCombat (alvo) e o FarCombat (chance de vencer).
 */
package dev.imstillhere.jnpc;

import dev.imstillhere.ImStillHere;
import dev.imstillhere.ai.JnpcBrain;
import io.netty.buffer.Unpooled;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

/**
 * O Debug Status Viewer: texto de vida, fome, ação e chances acima dos JNPCs, só para quem ligou.
 * Só métodos estáticos.
 */
public final class StatusViewer {

	/**
	 * De quantos em quantos ticks o texto é atualizado. 10 ticks = 0,5 s: rápido o bastante para ver a
	 * vida cair numa luta, sem mandar pacotes a cada tick. Para mudar, troque este número.
	 */
	private static final int REFRESH_TICKS = 10;

	/**
	 * De quantos em quantos ticks a chance de vencer é recalculada. A conta cria um monstro de teste
	 * (FarCombat), por isso vale guardá-la um pouco: 40 ticks = 2 s.
	 */
	private static final int CHANCE_REFRESH_TICKS = 40;

	/**
	 * Quanto o texto sobe acima do ponto onde o passageiro "senta" (o alto da cabeça), em blocos. 0,3 põe a
	 * linha de baixo do texto mais ou menos onde o jogo desenharia o nick (que ele esconde; ver ARMADILHA).
	 */
	private static final float TEXT_HEIGHT_OFFSET = 0.3F;

	/** Números com vírgula decimal, como no português do Brasil ("18,5" em vez de "18.5"). */
	private static final Locale NUMBERS = Locale.of("pt", "BR");

	/** Cor do fundo do texto, em ARGB (0x40000000 = preto com 25% de opacidade, o padrão do nick). */
	private static final int BACKGROUND_COLOR = 0x40000000;

	/** Laranja da fome (RGB). O vermelho da vida é o vermelho padrão do chat (ChatFormatting.RED). */
	private static final int HUNGER_COLOR = 0xFFA500;

	/** Quem ligou o viewer (UUID do jogador real). */
	private static final Set<UUID> VIEWERS = new HashSet<>();

	/** O Text Display "de mentira" de cada JNPC, pelo UUID do JNPC. O id dele é o que vai nos pacotes. */
	private static final Map<UUID, Display.TextDisplay> DISPLAYS = new HashMap<>();

	/** Os JNPCs cujo texto cada viewer já recebeu (para não criar duas vezes nem apagar o que não existe). */
	private static final Map<UUID, Set<UUID>> SHOWN = new HashMap<>();

	/** Chance de vencer guardada por JNPC: {tick da conta, id do alvo, chance}. Ver CHANCE_REFRESH_TICKS. */
	private static final Map<UUID, double[]> CHANCE_CACHE = new HashMap<>();

	/** Ticks desde a última atualização. */
	private static int ticksSinceRefresh;

	/** Construtor privado: a classe só tem métodos estáticos. */
	private StatusViewer() {
	}

	/**
	 * Liga ou desliga o viewer para um jogador real.
	 *
	 * @param viewer quem digitou o comando
	 * @param on     {@code true} para ligar, {@code false} para desligar, {@code null} para inverter
	 * @return {@code true} se ficou ligado
	 */
	public static boolean toggle(ServerPlayer viewer, @Nullable Boolean on) {
		boolean enable = on != null ? on : !VIEWERS.contains(viewer.getUUID());
		if (enable) {
			VIEWERS.add(viewer.getUUID());
			// Os JNPCs que o cliente já vê: getPlayersWatching (do NeoForge) diz quem está recebendo os
			// pacotes de cada entidade.
			for (ServerPlayer player : viewer.level().getServer().getPlayerList().getPlayers()) {
				if (player instanceof JnpcPlayer jnpc && jnpc.level() instanceof ServerLevel level
						&& level.getChunkSource().chunkMap.getPlayersWatching(jnpc).contains(viewer)) {
					show(viewer, jnpc);
				}
			}
		} else {
			hideAll(viewer);
			VIEWERS.remove(viewer.getUUID());
		}
		return enable;
	}

	/**
	 * Evento do NeoForge: um jogador começou a "ver" uma entidade (o servidor acabou de mandar a entidade
	 * para o cliente dele). Se for um JNPC e o jogador ligou o viewer, o texto nasce junto.
	 *
	 * <p>ORDEM: o NeoForge dispara este evento DEPOIS de mandar o pacote do JNPC (ServerEntity.addPairing).
	 * Se o texto fosse antes, o cliente não teria em quem montá-lo.
	 *
	 * @param event o evento
	 */
	public static void onStartTracking(PlayerEvent.StartTracking event) {
		if (event.getEntity() instanceof ServerPlayer viewer && VIEWERS.contains(viewer.getUUID())
				&& event.getTarget() instanceof JnpcPlayer jnpc) {
			show(viewer, jnpc);
		}
	}

	/**
	 * Evento do NeoForge: um jogador deixou de ver uma entidade (longe, saiu do mundo, trocou de dimensão).
	 * O cliente apaga o JNPC, mas não o passageiro: o texto ficaria parado no ar, então é apagado aqui.
	 *
	 * @param event o evento
	 */
	public static void onStopTracking(PlayerEvent.StopTracking event) {
		if (event.getEntity() instanceof ServerPlayer viewer && event.getTarget() instanceof JnpcPlayer jnpc) {
			hide(viewer, jnpc.getUUID());
		}
	}

	/**
	 * Evento do NeoForge: um jogador saiu do servidor. Quem ligou o viewer deixa de estar na lista (ao
	 * voltar, precisa ligar de novo). Os textos somem sozinhos com a saída do cliente.
	 *
	 * @param event o evento
	 */
	public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
		VIEWERS.remove(event.getEntity().getUUID());
		SHOWN.remove(event.getEntity().getUUID());
	}

	/**
	 * Fim de cada tick do servidor: a cada REFRESH_TICKS, atualiza o texto de cada JNPC que algum viewer
	 * está vendo e manda a mudança só para esses viewers.
	 *
	 * @param event o evento
	 */
	public static void onServerTick(ServerTickEvent.Post event) {
		if (VIEWERS.isEmpty() || ++ticksSinceRefresh < REFRESH_TICKS) {
			return;
		}
		ticksSinceRefresh = 0;
		MinecraftServer server = event.getServer();
		Set<UUID> alive = new HashSet<>();
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (!(player instanceof JnpcPlayer jnpc)) {
				continue;
			}
			alive.add(jnpc.getUUID());
			List<ServerPlayer> watching = new java.util.ArrayList<>();
			for (UUID viewerId : VIEWERS) {
				Set<UUID> shown = SHOWN.get(viewerId);
				ServerPlayer viewer = server.getPlayerList().getPlayer(viewerId);
				if (viewer != null && shown != null && shown.contains(jnpc.getUUID())) {
					watching.add(viewer);
				}
			}
			if (watching.isEmpty()) {
				continue;
			}
			Display.TextDisplay display = displayOf(jnpc);
			configure(display, buildText(jnpc));
			// packDirty: só o que mudou desde a última vez (null = nada mudou, nada a mandar).
			List<SynchedEntityData.DataValue<?>> changed = display.getEntityData().packDirty();
			ClientboundSetPassengersPacket mount = mountPacket(jnpc.getId(), display.getId());
			for (ServerPlayer viewer : watching) {
				if (changed != null) {
					viewer.connection.send(new ClientboundSetEntityDataPacket(display.getId(), changed));
				}
				viewer.connection.send(mount);
			}
		}
		// JNPCs que saíram do mundo: o texto deles já foi apagado no StopTracking; aqui só a memória.
		DISPLAYS.keySet().retainAll(alive);
		CHANCE_CACHE.keySet().retainAll(alive);
	}

	/**
	 * Manda para um viewer o texto de um JNPC: "nasceu uma entidade de texto", "o texto é este" e "está
	 * montada no JNPC".
	 *
	 * @param viewer quem vai ver
	 * @param jnpc   o JNPC
	 */
	private static void show(ServerPlayer viewer, JnpcPlayer jnpc) {
		Set<UUID> shown = SHOWN.computeIfAbsent(viewer.getUUID(), id -> new HashSet<>());
		if (!shown.add(jnpc.getUUID())) {
			return; // já recebeu
		}
		Display.TextDisplay display = displayOf(jnpc);
		configure(display, buildText(jnpc));
		display.getEntityData().packDirty(); // zera o "mudou": o pacote abaixo já leva tudo
		Vec3 pos = jnpc.position();
		viewer.connection.send(new ClientboundAddEntityPacket(display.getId(), display.getUUID(), pos.x, pos.y, pos.z, 0.0F, 0.0F,
				EntityType.TEXT_DISPLAY, 0, Vec3.ZERO, 0.0));
		// getNonDefaultValues: tudo o que é diferente do padrão (texto, fundo, altura, "olhar para a câmera").
		List<SynchedEntityData.DataValue<?>> values = display.getEntityData().getNonDefaultValues();
		if (values != null) {
			viewer.connection.send(new ClientboundSetEntityDataPacket(display.getId(), values));
		}
		viewer.connection.send(mountPacket(jnpc.getId(), display.getId()));
	}

	/**
	 * Apaga do cliente de um viewer o texto de um JNPC.
	 *
	 * @param viewer quem via
	 * @param jnpcId o UUID do JNPC
	 */
	private static void hide(ServerPlayer viewer, UUID jnpcId) {
		Set<UUID> shown = SHOWN.get(viewer.getUUID());
		if (shown == null || !shown.remove(jnpcId)) {
			return;
		}
		Display.TextDisplay display = DISPLAYS.get(jnpcId);
		if (display != null) {
			viewer.connection.send(new ClientboundRemoveEntitiesPacket(display.getId()));
		}
	}

	/**
	 * Apaga do cliente de um viewer todos os textos (o viewer foi desligado).
	 *
	 * @param viewer quem via
	 */
	private static void hideAll(ServerPlayer viewer) {
		Set<UUID> shown = SHOWN.get(viewer.getUUID());
		if (shown == null) {
			return;
		}
		for (UUID jnpcId : Set.copyOf(shown)) {
			hide(viewer, jnpcId);
		}
		SHOWN.remove(viewer.getUUID());
	}

	/**
	 * O Text Display "de mentira" de um JNPC, criado na primeira vez. É um objeto Java comum: NUNCA é
	 * adicionado ao mundo (nada de addFreshEntity). O construtor só reserva um id de entidade novo, que
	 * não colide com nenhuma entidade de verdade (o jogo conta os ids num contador único).
	 *
	 * @param jnpc o JNPC
	 * @return o Text Display dele
	 */
	private static Display.TextDisplay displayOf(JnpcPlayer jnpc) {
		return DISPLAYS.computeIfAbsent(jnpc.getUUID(), id -> new Display.TextDisplay(EntityType.TEXT_DISPLAY, jnpc.level()));
	}

	/**
	 * Põe o texto e a aparência no Text Display.
	 *
	 * <p>POR QUE PELO NBT: os métodos que mudam o texto, o fundo e o "olhar para a câmera" são privados no
	 * jogo. O caminho público é o mesmo que o /summon usa: ler os dados de um NBT ({@code Entity.load}).
	 * Os nomes e os formatos são os do Display.java da 1.21.1: "text" é o texto em JSON (o formato de
	 * texto do jogo), "billboard" e "background" são valores simples e "transformation" é gravado pelo
	 * próprio Codec do jogo (Transformation.EXTENDED_CODEC), o mesmo que o Display usa para ler.
	 *
	 * @param display o Text Display
	 * @param text    o texto
	 */
	private static void configure(Display.TextDisplay display, Component text) {
		CompoundTag tag = new CompoundTag();
		tag.putString("text", Component.Serializer.toJson(text, display.registryAccess()));
		// "center": o texto sempre vira de frente para quem olha, como o nick.
		tag.putString("billboard", "center");
		tag.putInt("background", BACKGROUND_COLOR);
		// "alignment" (alinhamento do texto): a 1.21.1 sempre tenta ler este campo e, se ele falta, escreve
		// "Display entity Not a string" no log a cada atualização (achado no teste de 2026-12-13). "center"
		// é o valor padrão do jogo, então nada muda na tela.
		tag.putString("alignment", "center");
		// Deslocamento para cima (TEXT_HEIGHT_OFFSET), sem rotação e em tamanho normal.
		com.mojang.math.Transformation transformation = new com.mojang.math.Transformation(
				new org.joml.Vector3f(0.0F, TEXT_HEIGHT_OFFSET, 0.0F), new org.joml.Quaternionf(),
				new org.joml.Vector3f(1.0F, 1.0F, 1.0F), new org.joml.Quaternionf());
		com.mojang.math.Transformation.EXTENDED_CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, transformation)
				.ifSuccess(encoded -> tag.put("transformation", encoded));
		// 1.21.1: a entidade lê o CompoundTag direto (a 26.1.2 usava um ValueInput).
		display.load(tag);
	}

	/**
	 * Monta o texto do JNPC: nick (branco), vida (vermelho), fome e saciedade (laranja), ação e, quando
	 * houver, a chance de vencer o alvo.
	 *
	 * <p>SACIEDADE: o nome que usamos para a "saturação" do jogo, uma reserva escondida que é gasta antes
	 * da barra de fome. Com saciedade, a barra de fome não desce.
	 *
	 * @param jnpc o JNPC
	 * @return o texto, com uma linha por informação
	 */
	private static Component buildText(JnpcPlayer jnpc) {
		// O nick primeiro: o jogo o esconde enquanto o texto está montado no JNPC (ver ARMADILHA no topo).
		MutableComponent text = Component.literal(jnpc.getScoreboardName()).withStyle(ChatFormatting.WHITE);
		text.append(Component.literal(String.format(NUMBERS, "\n❤ Vida %.1f/%.0f", jnpc.getHealth(), jnpc.getMaxHealth()))
				.withStyle(ChatFormatting.RED));
		text.append(Component.literal(String.format(NUMBERS, "\nFome %d/20 · Saciedade %.1f",
				jnpc.getFoodData().getFoodLevel(), jnpc.getFoodData().getSaturationLevel()))
				.withStyle(style -> style.withColor(TextColor.fromRgb(HUNGER_COLOR))));
		JnpcBrain brain = jnpc.brain();
		String action = brain != null ? brain.describe() : "parado";
		text.append(Component.literal("\nAção: " + action).withStyle(ChatFormatting.WHITE));
		String chance = chanceLine(jnpc, brain);
		if (chance != null) {
			text.append(Component.literal("\n" + chance).withStyle(ChatFormatting.YELLOW));
		}
		return text;
	}

	/**
	 * A linha da chance de vencer, só quando o JNPC luta ou caça. As contas são as que o mod já usa nas
	 * decisões: FarCombat.winChanceAgainstPlayer (lutar ou fugir de um jogador, PlayerThreat) e
	 * FarCombat.winChance (lutas longe e o homem do Fim, GazeGuard). Guardada por CHANCE_REFRESH_TICKS.
	 *
	 * @param jnpc  o JNPC
	 * @param brain o cérebro dele, ou {@code null}
	 * @return a linha, ou {@code null} se não há luta
	 */
	private static @Nullable String chanceLine(JnpcPlayer jnpc, @Nullable JnpcBrain brain) {
		LivingEntity target = brain != null ? brain.combat().target() : null;
		if (target == null || !target.isAlive()) {
			CHANCE_CACHE.remove(jnpc.getUUID());
			return null;
		}
		long now = jnpc.level().getGameTime();
		double[] cached = CHANCE_CACHE.get(jnpc.getUUID());
		double chance;
		if (cached != null && cached[1] == target.getId() && now - (long) cached[0] < CHANCE_REFRESH_TICKS) {
			chance = cached[2];
		} else {
			chance = target instanceof Player player
					? FarCombat.winChanceAgainstPlayer(jnpc, player)
					: FarCombat.winChance(jnpc, BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()));
			CHANCE_CACHE.put(jnpc.getUUID(), new double[] {now, target.getId(), chance});
		}
		return String.format(NUMBERS, "Chance de vencer %s: %.0f%%", target.getName().getString(), chance * 100.0);
	}

	/**
	 * Monta o pacote "o passageiro do veículo X é a entidade Y".
	 *
	 * <p>POR QUE ASSIM: o construtor público do pacote lê os passageiros de uma entidade de verdade (e o
	 * texto não é passageiro de verdade do JNPC). O caminho é escrever os dois números num buffer, no mesmo
	 * formato do pacote (id do veículo e lista de ids), e deixar o próprio leitor do pacote montá-lo.
	 *
	 * @param vehicleId id do JNPC
	 * @param passengerId id do Text Display
	 * @return o pacote
	 */
	private static ClientboundSetPassengersPacket mountPacket(int vehicleId, int passengerId) {
		FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
		try {
			buffer.writeVarInt(vehicleId);
			buffer.writeVarIntArray(new int[] {passengerId});
			return ClientboundSetPassengersPacket.STREAM_CODEC.decode(buffer);
		} finally {
			buffer.release();
		}
	}
}
