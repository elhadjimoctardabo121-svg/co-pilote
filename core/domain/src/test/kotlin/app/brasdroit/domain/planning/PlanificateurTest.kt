package app.brasdroit.domain.planning

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalTime

class PlanificateurTest {
    private fun planifier(
        taches: List<Tache>,
        evenements: List<Evenement> = emptyList(),
        p: Parametres = PARAMS,
        maintenant: Instant = MAINTENANT,
    ) = Planificateur.planifier(JOUR, taches, evenements, p, maintenant)

    private fun Plan.debutDe(id: Long): Instant? = placements.firstOrNull { it.tache.id == id }?.creneau?.debut

    @Test
    fun `journee vide sans tache`() {
        val plan = planifier(emptyList())
        assertTrue(plan.placements.isEmpty())
        assertTrue(plan.nonPlacees.isEmpty())
        assertEquals(NiveauCharge.LEGERE, plan.charge.niveau)
        assertEquals(listOf(Creneau(h(7), h(21))), plan.creneauxLibres)
    }

    @Test
    fun `une tache due aujourd'hui est placee des le debut de journee`() {
        val plan = planifier(listOf(dueAujourdhui(1, duree = 60)))
        assertEquals(Creneau(h(7), h(8)), plan.placements.single().creneau)
    }

    @Test
    fun `la tache est placee apres l'evenement du matin`() {
        val plan = planifier(listOf(dueAujourdhui(1, duree = 60)), listOf(evt(1, h(7), h(9))))
        assertEquals(h(9), plan.debutDe(1))
    }

    @Test
    fun `une tache plus longue que tout creneau est a decouper`() {
        val plan = planifier(listOf(dueAujourdhui(1, duree = 900)))
        assertEquals(MotifNonPlacee.TROP_LONGUE, plan.nonPlacees.single().motif)
        assertEquals(ActionProposee.DECOUPER, plan.propositions.single().action)
    }

    @Test
    fun `la surcharge est detectee et dite`() {
        val taches = (1L..4L).map { dueAujourdhui(it, duree = 240) }
        val plan = planifier(taches)
        assertTrue(plan.charge.surcharge)
        assertEquals(NiveauCharge.SURCHARGE, plan.charge.niveau)
        assertEquals(960, plan.charge.minutesDemandees)
        assertEquals(2, plan.placements.size)
        assertTrue(plan.nonPlacees.all { it.motif == MotifNonPlacee.PLUS_DE_PLACE })
    }

    @Test
    fun `chaque tache qui ne tient pas recoit la proposition adaptee`() {
        val gros = dueAujourdhui(1, duree = 700, importance = 5)
        val critique = dueAujourdhui(2, importance = 5)
        val moyenne = dueAujourdhui(3, importance = 3)
        val faible = dueAujourdhui(4, importance = 1)
        val plan = planifier(listOf(gros, critique, moyenne, faible))
        val actions = plan.propositions.associate { it.tache.id to it.action }
        assertEquals(ActionProposee.DECIDER, actions[2])
        assertEquals(ActionProposee.REPORTER, actions[3])
        assertEquals(ActionProposee.DELEGUER_OU_SUPPRIMER, actions[4])
        assertEquals(1, plan.placements.size)
    }

    @Test
    fun `le tampon de 15 pour cent est reserve`() {
        val deuxGrosses = listOf(dueAujourdhui(1, duree = 400), dueAujourdhui(2, duree = 400))
        assertEquals(1, planifier(deuxGrosses).placements.size)
        assertEquals(2, planifier(deuxGrosses, p = Parametres(tamponPourcent = 0)).placements.size)
    }

    @Test
    fun `une tache bloquee par une dependance n'est pas placee`() {
        val a = dueAujourdhui(1)
        val b = tache(2, echeance = h(18), dependDe = setOf(1))
        val plan = planifier(listOf(a, b))
        assertEquals(listOf(1L), plan.placements.map { it.tache.id })
        assertEquals(MotifNonPlacee.BLOQUEE_PAR_DEPENDANCE, plan.nonPlacees.single().motif)
        assertTrue(plan.propositions.isEmpty())
    }

    @Test
    fun `la dependance terminee debloque la tache`() {
        val a = tache(1, faite = true)
        val b = tache(2, echeance = h(18), dependDe = setOf(1))
        assertEquals(listOf(2L), planifier(listOf(a, b)).placements.map { it.tache.id })
    }

    @Test
    fun `une dependance inconnue est ignoree`() {
        val b = tache(2, echeance = h(18), dependDe = setOf(999))
        assertEquals(1, planifier(listOf(b)).placements.size)
    }

    @Test
    fun `une tache deja faite n'est jamais planifiee`() {
        assertTrue(planifier(listOf(tache(1, echeance = h(18), faite = true))).placements.isEmpty())
    }

    @Test
    fun `la tache exigeante prend le matin et la legere l'apres-midi`() {
        val exigeante = dueAujourdhui(1, energie = Energie.ELEVEE)
        val legere = dueAujourdhui(2, energie = Energie.FAIBLE)
        val plan = planifier(listOf(exigeante, legere), listOf(evt(1, h(12), h(13))))
        assertEquals(h(7), plan.debutDe(1))
        assertEquals(h(13), plan.debutDe(2))
    }

    @Test
    fun `la tache legere retombe sur le matin s'il n'y a pas d'apres-midi libre`() {
        val plan = planifier(listOf(dueAujourdhui(1, energie = Energie.FAIBLE)), listOf(evt(1, h(13), h(21))))
        assertEquals(h(7), plan.debutDe(1))
    }

    @Test
    fun `les taches de meme categorie sont regroupees dans un creneau`() {
        val taches =
            listOf(
                dueAujourdhui(1, importance = 5, categorie = "Enseignement"),
                dueAujourdhui(2, importance = 4, categorie = "Hôpital"),
                dueAujourdhui(3, importance = 3, categorie = "Enseignement"),
            )
        assertEquals(listOf(1L, 3L, 2L), planifier(taches).placements.map { it.tache.id })
    }

    @Test
    fun `le jour en cours rien n'est place avant maintenant`() {
        val plan = planifier(listOf(dueAujourdhui(1)), maintenant = h(10, 2))
        assertEquals(h(10, 5), plan.debutDe(1))
    }

    @Test
    fun `une tache en retard passe avant une tache du jour`() {
        val retard = tache(2, echeance = h(10, date = JOUR.minusDays(1)))
        val plan = planifier(listOf(dueAujourdhui(1), retard))
        assertEquals(listOf(2L, 1L), plan.placements.map { it.tache.id })
    }

    @Test
    fun `une tache proche comble le temps libre mais pas une tache lointaine`() {
        val proche = tache(1, echeance = h(10, date = JOUR.plusDays(3)))
        val lointaine = tache(2, echeance = h(10, date = JOUR.plusDays(30)))
        val plan = planifier(listOf(proche, lointaine))
        assertEquals(listOf(1L), plan.placements.map { it.tache.id })
        assertTrue(plan.nonPlacees.isEmpty())
    }

    @Test
    fun `sans echeance seule l'importance elevee est proposee`() {
        val plan = planifier(listOf(tache(1, importance = 5), tache(2, importance = 3)))
        assertEquals(listOf(1L), plan.placements.map { it.tache.id })
    }

    @Test
    fun `une tache de demain qui ne tient pas ne fait pas de bruit`() {
        val plein = dueAujourdhui(1, duree = 714)
        val demain = tache(2, echeance = h(10, date = JOUR.plusDays(1)))
        val plan = planifier(listOf(plein, demain))
        assertEquals(listOf(1L), plan.placements.map { it.tache.id })
        assertTrue(plan.nonPlacees.isEmpty())
    }

    @Test
    fun `le plan est deterministe`() {
        val taches = (1L..6L).map { dueAujourdhui(it, importance = (it % 5).toInt() + 1) }
        assertEquals(planifier(taches), planifier(taches.reversed()))
    }

    @Test
    fun `les conflits d'agenda et les evenements de la journee figurent au plan`() {
        val jourEntier = evt(3, h(0), h(0, date = JOUR.plusDays(1)), toutLaJournee = true)
        val plan = planifier(emptyList(), listOf(evt(1, h(9), h(11)), evt(2, h(10), h(12)), jourEntier))
        assertEquals(1, plan.conflits.size)
        assertEquals(listOf(3L), plan.evenementsToutLaJournee.map { it.id })
        assertEquals(2, plan.evenements.size)
    }

    @Test
    fun `aucune tache ne chevauche un evenement, une plage protegee ou une autre tache`() {
        val p =
            Parametres(plagesProtegees = listOf(PlageProtegee("Déjeuner", LocalTime.of(13, 0), LocalTime.of(14, 0))))
        val evenements = listOf(evt(1, h(9), h(10, 30)), evt(2, h(12), h(13)))
        val taches = (1L..8L).map { dueAujourdhui(it, duree = 45, importance = (it % 5).toInt() + 1) }
        val plan = planifier(taches, evenements, p)

        val interdits =
            evenements.map { Creneau(it.debut, it.fin) } + Creneau(h(13), h(14))
        val creneaux = plan.placements.map { it.creneau }
        creneaux.forEach { c ->
            assertTrue(c.debut >= h(7) && c.fin <= h(21))
            interdits.forEach { assertFalse("$c chevauche $it", chevauche(c, it)) }
        }
        for (i in creneaux.indices) {
            for (j in i + 1 until creneaux.size) assertFalse(chevauche(creneaux[i], creneaux[j]))
        }
        assertEquals(8, plan.placements.size)
    }

    @Test
    fun `journee entierement occupee`() {
        val plan = planifier(listOf(dueAujourdhui(1)), listOf(evt(1, h(7), h(21))))
        assertTrue(plan.placements.isEmpty())
        assertEquals(MotifNonPlacee.PLUS_DE_PLACE, plan.nonPlacees.single().motif)
        assertTrue(plan.charge.surcharge)
        assertEquals(Double.POSITIVE_INFINITY, plan.charge.ratio, 0.0)
    }

    @Test
    fun `fuseau Paris la tache est placee a 7 h locale`() {
        val p = Parametres(zone = PARIS)
        val t = tache(1, echeance = h(18, zone = PARIS))
        val plan = Planificateur.planifier(JOUR, listOf(t), emptyList(), p, h(5, zone = PARIS))
        assertEquals(
            h(7, zone = PARIS),
            plan.placements
                .single()
                .creneau.debut,
        )
    }

    @Test
    fun `les creneaux restants apparaissent apres placement`() {
        val plan = planifier(listOf(dueAujourdhui(1, duree = 60)))
        assertEquals(listOf(Creneau(h(8), h(21))), plan.creneauxLibres)
    }

    @Test
    fun `chaque placement porte sa justification`() {
        val plan = planifier(listOf(tache(1, importance = 4, echeance = h(18))))
        assertTrue(
            plan.placements
                .single()
                .raison
                .contains("importance 4/5"),
        )
    }

    @Test
    fun `les niveaux de charge suivent le ratio`() {
        fun niveau(demandees: Long) = Charge(840, 714, demandees, 0).niveau
        assertEquals(NiveauCharge.LEGERE, niveau(200))
        assertEquals(NiveauCharge.NORMALE, niveau(400))
        assertEquals(NiveauCharge.CHARGEE, niveau(650))
        assertEquals(NiveauCharge.SURCHARGE, niveau(800))
    }
}
