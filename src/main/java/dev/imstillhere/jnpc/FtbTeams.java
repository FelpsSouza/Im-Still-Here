/*
 * FtbTeams.java: pergunta ao mod FTB Teams (vem no All The Mods 10) se dois jogadores são do mesmo time.
 *
 * PARA QUE SERVE: o JNPC que segue alguém tolera golpes de companheiros (ver FollowTolerance), e quem está
 * no mesmo time do FTB Teams é companheiro.
 *
 * SEM DEPENDER DO MOD: o I'm Still Here precisa funcionar com e sem o FTB Teams. Por isso ele não é uma
 * dependência do build: as classes dele são procuradas pelo NOME, com o servidor ligado ("reflexão", o jeito
 * do Java de usar uma classe que talvez não exista). Sem o mod, a resposta é sempre "não".
 *
 * O QUE É CHAMADO (conferido no ftb-teams-neoforge-2101.1.10, o do ATM 10):
 *   FTBTeamsAPI.api().getManager().arePlayersInSameTeam(uuid1, uuid2)
 *
 * ARMADILHA: se uma versão futura do FTB Teams mudar esses nomes, a primeira pergunta falha, um aviso vai
 * para o log e o mod passa a responder "não" (os times do próprio jogo e o tempo próximo continuam valendo).
 *
 * CONEXÕES: usado só pelo FollowTolerance.
 */
package dev.imstillhere.jnpc;

import dev.imstillhere.ImStillHere;
import java.lang.reflect.Method;
import java.util.UUID;
import net.neoforged.fml.ModList;

/**
 * Ponte opcional com o FTB Teams. Só métodos estáticos.
 */
public final class FtbTeams {

	/** O id do mod FTB Teams. */
	private static final String MOD_ID = "ftbteams";

	/** O pacote da API do FTB Teams (as classes que ele oferece a outros mods). */
	private static final String API_PACKAGE = "dev.ftb.mods.ftbteams.api.";

	/** {@code true} depois de uma falha: não tenta de novo, para não encher o log a cada golpe. */
	private static boolean broken;

	/** Só métodos estáticos: ninguém cria um FtbTeams. */
	private FtbTeams() {
	}

	/**
	 * Diz se os dois jogadores estão no mesmo time do FTB Teams.
	 *
	 * @param first  o UUID de um jogador
	 * @param second o UUID do outro
	 * @return {@code true} se estão; {@code false} se não, ou sem o mod instalado
	 */
	public static boolean sameTeam(UUID first, UUID second) {
		if (broken || !ModList.get().isLoaded(MOD_ID)) {
			return false;
		}
		try {
			Object api = Class.forName(API_PACKAGE + "FTBTeamsAPI").getMethod("api").invoke(null);
			// Os métodos são procurados nas INTERFACES da API, e não na classe do objeto recebido: a classe de
			// dentro do mod pode não ser pública, e o Java recusaria a chamada.
			Class<?> apiType = Class.forName(API_PACKAGE + "FTBTeamsAPI$API");
			if (!(boolean) apiType.getMethod("isManagerLoaded").invoke(api)) {
				return false; // o FTB Teams ainda não abriu os times deste mundo
			}
			Object manager = apiType.getMethod("getManager").invoke(api);
			Method question = Class.forName(API_PACKAGE + "TeamManager").getMethod("arePlayersInSameTeam", UUID.class, UUID.class);
			return (boolean) question.invoke(manager, first, second);
		} catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
			broken = true;
			ImStillHere.LOGGER.warn("Could not ask FTB Teams about teams; ignoring its teams from now on", error);
			return false;
		}
	}
}
