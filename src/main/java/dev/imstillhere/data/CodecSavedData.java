/*
 * CodecSavedData.java: base comum dos "saved data" do mod (dados do mundo gravados num arquivo próprio).
 *
 * POR QUE EXISTE (port para a 1.21.1): na 26.1.2, um SavedData era descrito por um SavedDataType (id,
 * como criar um vazio e um Codec), e o jogo lia e gravava sozinho pelo Codec, num armazenamento do
 * servidor inteiro (MinecraftServer.getDataStorage). Na 1.21.1 isso não existe:
 *   - o armazenamento fica em cada dimensão; o costume (e o que o próprio jogo faz para dados do mundo
 *     todo, como o placar) é usar o da dimensão principal, server.overworld().getDataStorage();
 *   - cada SavedData grava a si mesmo no método save(CompoundTag, HolderLookup.Provider), e a leitura é
 *     dada por uma "fábrica" (SavedData.Factory: como criar um vazio e como ler do NBT).
 * Esta classe faz a ponte: as classes do mod continuam descritas por um Codec (como na 26.1.2), e aqui
 * o Codec é usado para gravar (save) e para ler (factory).
 *
 * CODEC: uma "receita" que diz como transformar um objeto Java em dados salvos (NBT, JSON) e de volta.
 * REGISTRYOPS: o Codec precisa conhecer os registros do jogo (itens, encantamentos...) para gravar e ler
 * itens com componentes; RegistryOps.create junta o formato (NBT) e esses registros.
 *
 * ARQUIVO: world/data/<nome>.dat (ex.: world/data/im_still_here_jnpcs.dat). Na 26.1.2 era
 * world/data/im_still_here/<nome>.dat; mundos da 26.1.2 não abrem na 1.21.1, então não há o que migrar.
 *
 * CONEXÕES: base de JnpcSavedData, EventSavedData, ExpeditionCatalog e OverflowChests.
 */
package dev.imstillhere.data;

import com.mojang.serialization.Codec;
import dev.imstillhere.ImStillHere;
import java.util.function.Supplier;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * SavedData gravado e lido por um Codec.
 *
 * @param <T> a própria classe filha (ex.: {@code JnpcSavedData extends CodecSavedData<JnpcSavedData>}),
 *            para o Codec ter o tipo certo
 */
public abstract class CodecSavedData<T extends CodecSavedData<T>> extends SavedData {

	/**
	 * A receita de gravação da classe filha (o CODEC dela).
	 *
	 * @return o Codec
	 */
	protected abstract Codec<T> codec();

	/**
	 * Grava este objeto no NBT do arquivo (chamado pelo jogo nas gravações automáticas e ao desligar, só
	 * se o objeto estiver "sujo": ver SavedData.setDirty).
	 *
	 * <p>Se a gravação falhar (um valor que o Codec não sabe gravar), o erro vai para o log e o arquivo
	 * fica com o que deu para gravar; o jogo não trava.
	 *
	 * @param tag       o NBT do arquivo, vazio
	 * @param registries os registros do jogo
	 * @return o mesmo NBT, preenchido
	 */
	@Override
	@SuppressWarnings("unchecked")
	public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
		this.codec().encodeStart(RegistryOps.create(NbtOps.INSTANCE, registries), (T) this)
				.resultOrPartial(error -> ImStillHere.LOGGER.error("Could not save {}: {}", this.getClass().getSimpleName(), error))
				.ifPresent(encoded -> {
					if (encoded instanceof CompoundTag compound) {
						tag.merge(compound);
					}
				});
		return tag;
	}

	/**
	 * Pega os dados do servidor, criando vazios se ainda não existirem (ou lendo do arquivo, se existir).
	 * Só funciona com o servidor já carregado (do evento "servidor ligando" em diante).
	 *
	 * <p>ARMADILHA: se o arquivo estiver estragado, a leitura usa o que conseguir ler ("partial"); se nada
	 * der para ler, começa vazio e o erro vai para o log. O arquivo velho só é substituído na próxima
	 * gravação.
	 *
	 * @param server o servidor
	 * @param name   o nome do arquivo, sem ".dat" (único entre todos os mods: comece com o id do mod)
	 * @param empty  como criar os dados vazios
	 * @param codec  a receita de leitura
	 * @param <T>    o tipo dos dados
	 * @return os dados (sempre o mesmo objeto enquanto o servidor estiver ligado)
	 */
	public static <T extends CodecSavedData<T>> T get(MinecraftServer server, String name, Supplier<T> empty, Codec<T> codec) {
		SavedData.Factory<T> factory = new SavedData.Factory<>(empty,
				(tag, registries) -> codec.parse(RegistryOps.create(NbtOps.INSTANCE, registries), tag)
						.resultOrPartial(error -> ImStillHere.LOGGER.error("Could not read {}: {}", name, error))
						.orElseGet(empty),
				null); // sem conversor de versões (DataFixTypes): o jogo aceita null
		return server.overworld().getDataStorage().computeIfAbsent(factory, name);
	}
}
