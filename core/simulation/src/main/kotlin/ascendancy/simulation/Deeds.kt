package ascendancy.simulation

import ascendancy.model.*

/** Small changes that stories make. Each touches one existing value and keeps it inside its limits. */
internal fun WorldState.economyAt(place: EntityId, change: (LocalEconomy) -> LocalEconomy) = copy(systems = systems.map { s -> val e = s.economy; if (s.id == place && e != null) s.copy(economy = change(e)) else s })
internal fun WorldState.better(place: EntityId, infrastructure: Int = 0, security: Int = 0) = economyAt(place) { it.copy(infrastructure = (it.infrastructure + infrastructure).coerceIn(0, 100), security = (it.security + security).coerceIn(0, 100)) }
internal fun WorldState.stocked(place: EntityId, alloy: Long, fuel: Long) = economyAt(place) { e -> e.copy(stock = Resources(e.stock.credits, (e.stock.alloy + alloy).coerceAtLeast(0), (e.stock.fuel + fuel).coerceAtLeast(0))).let { it.copy(shortage = it.shortage && !(it.stock + it.output).covers(it.demand)) } }
internal fun WorldState.spendService(change: Resources, source: EntityId, reason: LedgerReason = LedgerReason.DECISION) = if (rules.unlimitedResources) this else booked(change, reason, source)
internal fun WorldState.purse(): Long = accounts.firstOrNull { it.id == player.accountId }?.balance?.credits ?: 0
internal fun WorldState.pocket(credits: Long) = copy(accounts = accounts.map { if (it.id == player.accountId) it.copy(balance = Resources((it.balance.credits + credits).coerceAtLeast(0), it.balance.alloy, it.balance.fuel)) else it })
internal fun WorldState.assessed(change: Int): WorldState { val m = membershipsByPerson[playerId].orEmpty().maxByOrNull { ranksById[it.rankId]?.level ?: 0 } ?: return this
    return copy(memberships = memberships.map { if (it.id == m.id) it.copy(assessment = (it.assessment + change).coerceIn(0, 100)) else it }) }
internal fun WorldState.assessed(person: EntityId, change: Int) = copy(memberships = memberships.map { if (it.personId == person) it.copy(assessment = (it.assessment + change).coerceIn(0, 100)) else it })
internal fun WorldState.renowned(change: Int) = copy(people = people.map { if (it.id == playerId) it.copy(condition = it.condition.copy(reputation = (it.condition.reputation + change).coerceIn(0, 100))) else it })
internal fun WorldState.heard(change: Int) = copy(council = council.copy(influence = (council.influence + change).coerceIn(0, 100)))
internal fun WorldState.formed(person: EntityId, stress: Int = 0, morale: Int = 0, experience: Int = 0, health: Int = 0) = copy(people = people.map { p -> if (p.id != person) p else p.copy(condition = p.condition.let {
    it.copy(stress = (it.stress + stress).coerceIn(0, 100), morale = (it.morale + morale).coerceIn(0, 100), experience = (it.experience + experience).coerceIn(0, 10_000), health = (it.health + health).coerceIn(1, 100)) }) })
internal fun WorldState.skilled(person: EntityId, skill: Skill, change: Int) = copy(people = people.map { if (it.id == person) it.copy(skills = it.skills.improve(skill, change)) else it })
/** Between two people, in both directions. */
internal fun WorldState.bound(a: EntityId, b: EntityId, trust: Int = 0, sympathy: Int = 0, respect: Int = 0, rivalry: Int = 0) = copy(relationships = relationships.map { r -> if (setOf(r.from, r.to) != setOf(a, b)) r else
    r.copy(trust = (r.trust + trust).coerceIn(0, 100), sympathy = (r.sympathy + sympathy).coerceIn(0, 100), respect = (r.respect + respect).coerceIn(0, 100), rivalry = (r.rivalry + rivalry).coerceIn(0, 100), lastInteractionHour = hour) })
internal fun WorldState.bound(person: EntityId, trust: Int = 0, sympathy: Int = 0, respect: Int = 0) = bound(playerId, person, trust, sympathy, respect)
/** The two know each other from now on. Nothing happens when they already do. */
internal fun WorldState.acquainted(person: EntityId, trust: Int = 14): WorldState = if (person == playerId || relationshipsByPerson[playerId].orEmpty().any { it.to == person }) this else
    copy(nextId = nextId + 2, relationships = relationships + Relationship(EntityId("relation.run.$nextId"), playerId, person, trust, 14, 18, types = setOf(RelationshipType.ACQUAINTANCE), lastInteractionHour = hour) +
        Relationship(EntityId("relation.run.${nextId + 1}"), person, playerId, trust, 14, 18, types = setOf(RelationshipType.ACQUAINTANCE), lastInteractionHour = hour))
internal fun WorldState.bondWith(person: EntityId) = relationshipsByPerson[person].orEmpty().firstOrNull { it.to == playerId } ?: relationshipsByPerson[playerId].orEmpty().firstOrNull { it.to == person }
/** Somebody really moves away. Null when there is no way. */
internal fun WorldState.moves(person: EntityId, target: EntityId): WorldState? = (TravelRules.quote(this, person, target) as? Quote.Available)?.value?.let { TravelRules.depart(this, person, it.copy(fare = 0)) }
