/*
 * DeadJnpc.java: a "ficha de morto" de um JNPC (ferramenta de debug, pedido do usuário em 2026-12-09).
 *
 * PARA QUE SERVE: quando o JNPC morre, a ficha normal (JnpcRecord) é apagada e o jogador volta na base no
 * próximo login. Para o comando de teste /ish debug resurrect poder trazer o JNPC de volta, a morte
 * guarda esta ficha pequena: quem era (perfil e aparência), onde morreu, quando e o que o matou.
 *
 * QUANDO SOME: quando o jogador entra no servidor (o JNPC acabou de vez) ou quando o JNPC é ressuscitado.
 *
 * CONEXÕES: gravada por JnpcManager.processDeaths, guardada na lista "dead" do JnpcSavedData (NBT, sobrevive
 * a reinícios), lida pelo /ish debug resurrect e pelo /ish debug allList.
 */
package dev.imstillhere.data;

import com.mojang.authlib.GameProfile;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.GlobalPos;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.entity.HumanoidArm;

/**
 * A ficha de um JNPC morto.
 *
 * @param profile            perfil do jogador (UUID, nome e skin), o mesmo da ficha normal
 * @param modelCustomisation partes da skin visíveis (chapéu, mangas...), como na ficha normal
 * @param mainHand           mão principal do jogador
 * @param deathPos           onde o JNPC morreu (posição do bloco e dimensão)
 * @param diedAtMillis       quando morreu, no relógio do computador (milissegundos)
 * @param killer             o que o matou, em texto ("Zumbi", "um jogador"...)
 */
public record DeadJnpc(GameProfile profile, int modelCustomisation, HumanoidArm mainHand, GlobalPos deathPos, long diedAtMillis,
		String killer) {

	/**
	 * Codec: a "receita" para gravar a ficha em NBT e ler de volta. Os nomes dos campos são os do arquivo.
	 */
	public static final Codec<DeadJnpc> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			// 1.21.1: o perfil (UUID, nome e skin) fica num campo "profile" (a 26.1.2 tinha um formato "solto").
			ExtraCodecs.GAME_PROFILE.fieldOf("profile").forGetter(DeadJnpc::profile),
			Codec.INT.fieldOf("model_customisation").forGetter(DeadJnpc::modelCustomisation),
			HumanoidArm.CODEC.fieldOf("main_hand").forGetter(DeadJnpc::mainHand),
			GlobalPos.CODEC.fieldOf("death_pos").forGetter(DeadJnpc::deathPos),
			Codec.LONG.fieldOf("died_at").forGetter(DeadJnpc::diedAtMillis),
			Codec.STRING.optionalFieldOf("killer", "").forGetter(DeadJnpc::killer)
	).apply(instance, DeadJnpc::new));

	/**
	 * Monta a ficha de morto a partir da ficha normal do JNPC que acabou de morrer.
	 *
	 * @param record   a ficha normal (ainda existe no momento da morte)
	 * @param deathPos onde ele morreu
	 * @param killer   o que o matou
	 * @return a ficha de morto, com a hora atual
	 */
	public static DeadJnpc of(JnpcRecord record, GlobalPos deathPos, String killer) {
		return new DeadJnpc(record.profile(), record.modelCustomisation(), record.mainHand(), deathPos, System.currentTimeMillis(), killer);
	}

	/**
	 * Uma ficha normal NOVA para o JNPC ressuscitado: como a de um logout (tarefas da primeira linha do livro,
	 * sem relógios de fome ou bolsa cheia, sem viagem, no mundo), com o perfil e a aparência do morto.
	 *
	 * @return a ficha nova, com a hora atual
	 */
	public JnpcRecord toFreshRecord() {
		return new JnpcRecord(this.profile, this.modelCustomisation, this.mainHand, System.currentTimeMillis(), 0, TravelInfo.NONE,
				JnpcRecord.NOT_STARVING, JnpcRecord.NOT_FULL_BAG, List.of(), List.of(), 0L, Optional.empty(), 0L, 0L,
				DangerProfile.UNKNOWN, WorkProfile.NONE);
	}

	/** @return o UUID do jogador */
	public UUID uuid() {
		return this.profile.getId();
	}

	/** @return o nome do jogador */
	public String name() {
		return this.profile.getName();
	}
}
