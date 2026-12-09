/*
 * EventSavedData.java: os dados dos eventos (Fase 6), salvos junto com o mundo.
 *
 * Arquivo no disco: world/data/i_still_here/events.dat
 *
 * O QUE GUARDA (cresce evento a evento):
 *  - a ficha de eventos de cada JNPC (JnpcEventState), por UUID do jogador: contadores da sessão,
 *    cooldowns, bônus e registros para o Diário.
 *
 * SAVED DATA (lembrete; ver JnpcSavedData): dados do mundo que não pertencem a bloco nem entidade. O jogo
 * só grava se o objeto estiver "sujo" (setDirty), por isso todo método que muda algo chama setDirty().
 *
 * CONEXÕES: lida e mudada pela EventRules (regras comuns dos eventos).
 */
package dev.istillhere.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.istillhere.IStillHere;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * Os dados dos eventos do mundo.
 */
public class EventSavedData extends SavedData {

	/**
	 * Codec do arquivo. UUIDUtil.STRING_CODEC grava o UUID como texto, porque as chaves de um mapa no
	 * NBT precisam ser textos.
	 */
	public static final Codec<EventSavedData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.unboundedMap(UUIDUtil.STRING_CODEC, JnpcEventState.CODEC).optionalFieldOf("jnpcs", Map.of()).forGetter(data -> Map.copyOf(data.jnpcs))
	).apply(instance, EventSavedData::new));

	/** Tipo do saved data: o id {@code i_still_here:events} vira o arquivo {@code world/data/i_still_here/events.dat}. */
	public static final SavedDataType<EventSavedData> TYPE = new SavedDataType<>(
			Identifier.fromNamespaceAndPath(IStillHere.MOD_ID, "events"), EventSavedData::new, CODEC);

	/** Fichas de eventos por UUID do jogador do JNPC. */
	private final Map<UUID, JnpcEventState> jnpcs = new HashMap<>();

	/** Cria os dados vazios (mundo novo ou sem o arquivo ainda). */
	public EventSavedData() {
	}

	/**
	 * Cria os dados a partir do arquivo (usado só pelo CODEC).
	 *
	 * @param jnpcs as fichas lidas
	 */
	private EventSavedData(Map<UUID, JnpcEventState> jnpcs) {
		this.jnpcs.putAll(jnpcs);
	}

	/**
	 * Pega os dados do servidor, criando vazios se ainda não existirem.
	 *
	 * @param server o servidor
	 * @return os dados (sempre o mesmo objeto enquanto o servidor estiver ligado)
	 */
	public static EventSavedData get(MinecraftServer server) {
		return server.getDataStorage().computeIfAbsent(TYPE);
	}

	/**
	 * A ficha de eventos de um JNPC, como está gravada (sem conferir a sessão; ver EventRules.state).
	 *
	 * @param uuid o UUID do jogador
	 * @return a ficha, ou {@link JnpcEventState#EMPTY}
	 */
	public JnpcEventState jnpc(UUID uuid) {
		return this.jnpcs.getOrDefault(uuid, JnpcEventState.EMPTY);
	}

	/**
	 * Grava a ficha de eventos de um JNPC.
	 *
	 * @param uuid  o UUID do jogador
	 * @param state a ficha nova
	 */
	public void putJnpc(UUID uuid, JnpcEventState state) {
		this.jnpcs.put(uuid, state);
		this.setDirty();
	}
}
