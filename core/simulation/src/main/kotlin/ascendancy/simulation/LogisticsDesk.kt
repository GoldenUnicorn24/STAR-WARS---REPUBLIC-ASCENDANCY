package ascendancy.simulation

import ascendancy.model.*

/** Numbers about the supply of one fleet, for screens and for the planning of officers. */
data class SupplyState(
    val tenders: Int, val stock: Stores, val capacity: Stores, val dailyUse: Int,
    /** Days until the first kind of provisions is used up, own stock of the ships included. Null at a base, where nothing runs out. */
    val days: Int?,
    /** Units one day's distribution can move. */
    val throughput: Int,
    val source: SupplySource, val lowest: Int,
    val next: Resupply?, val adequate: Boolean,
)

/** When and where the fleet gets new goods. [hour] is null while nothing is on the way there. */
data class Resupply(val systemId: EntityId, val hour: Long?, val travel: Int?)

/**
 * Daily supply without any clicks: shields, provisions, munition, fuel, routine maintenance, hangars and losses of craft.
 * Goods come from a base, from supply ships or from a friendly world, in this order. Every unit is paid or taken from a store.
 */
object LogisticsDesk {
    fun source(w: WorldState, fleet: Fleet): SupplySource = place(w, fleet).let { place ->
        when {
            !fleet.autoSupply -> SupplySource.PAUSED
            place == SupplySource.BASE -> place
            w.tenders(fleet.id).any { !w.inRepair(it) && it.hold.total > 0 } -> SupplySource.TENDER
            else -> place
        }
    }

    private fun place(w: WorldState, fleet: Fleet): SupplySource {
        if (fleet.voyage != null || w.system(fleet.systemId).controllerId != fleet.factionId) return SupplySource.NONE
        return if (base(w, fleet.systemId, fleet.factionId)) SupplySource.BASE else SupplySource.LOCAL
    }

    internal fun base(w: WorldState, system: EntityId, faction: EntityId) = w.systemsById[system]?.controllerId == faction && (w.shipyards.any { it.systemId == system && it.factionId == faction } ||
        w.facilities.any { it.systemId == system && it.kind in SUPPORT && w.organizationsById[it.organizationId]?.factionId == faction })

    private val SUPPORT = setOf(FacilityKind.BASE, FacilityKind.ACADEMY, FacilityKind.FOUNDRY)

    fun state(w: WorldState, fleet: Fleet): SupplyState {
        val ships = w.shipsByFleet[fleet.id].orEmpty()
        val tenders = ships.filter { it.tender }
        val stock = tenders.fold(Stores()) { sum, ship -> sum + ship.hold }
        val use = ships.sumOf { it.weight * Logistics.DAILY }
        val source = source(w, fleet)
        val own = ships.sumOf { it.systems.supply * it.weight }
        val at = place(w, fleet)
        val nearest = if (at == SupplySource.BASE) null else w.systems.asSequence().filter { base(w, it.id, fleet.factionId) }
            .mapNotNull { target -> Rules.shortestPath(w, fleet.factionId, fleet.voyage?.legs?.last() ?: fleet.systemId, target.id)?.let { target.id to it.hours } }.minWithOrNull(compareBy({ it.second }, { it.first.value }))
        val goal = fleet.voyage?.let { v -> v.legs.last().takeIf { base(w, it, fleet.factionId) } }
        return SupplyState(tenders.size, stock, Logistics.CAPACITY * tenders.size, use, if (at == SupplySource.BASE || use == 0) null else (stock.provisions + own) / use,
            Logistics.THROUGHPUT * tenders.size, source, ships.minOfOrNull { minOf(it.systems.supply, it.systems.ammo, it.systems.fuel) } ?: 100,
            when {
                at == SupplySource.BASE -> Resupply(fleet.systemId, (w.hour / 24 + 1) * 24, 0)
                goal != null -> Resupply(goal, fleet.voyage!!.arrivalHour, null)
                else -> nearest?.let { Resupply(it.first, null, it.second) }
            }, use == 0 || Logistics.CAPACITY.provisions * tenders.size / use >= Logistics.COMFORT_DAYS)
    }

    private class Bill(var account: Account?, val free: Boolean) {
        var cost = Resources(0, 0, 0)
        /** Takes as much as the account can pay, in percent of [goods]. */
        fun buy(goods: Stores): Stores {
            if (goods.total == 0 || free) return goods
            val left = (account ?: return Stores()).balance - cost
            val price = Logistics.price(goods)
            if (left.covers(price)) { cost += price; return goods }
            // Short of money: the part that can still be paid.
            val share = minOf(if (price.credits == 0L) 100 else left.credits * 100 / price.credits, if (price.alloy == 0L) 100 else left.alloy * 100 / price.alloy).coerceIn(0, 100).toInt()
            val part = Stores(goods.munition * share / 100, goods.fuel, goods.provisions * share / 100)
            if (!left.covers(Logistics.price(part))) return Stores(fuel = goods.fuel)
            cost += Logistics.price(part)
            return part
        }
        fun pay(credits: Long): Boolean {
            if (free) return true
            val sum = cost + Resources(credits, 0, 0)
            return account?.balance?.covers(sum) == true && true.also { cost = sum }
        }
    }

    internal class Round(val world: WorldState, val charges: List<Triple<Account, Resources, EntityId>>, val shortages: List<EntityId>)

    /** One day for every fleet. Ships in battle get nothing, ships in the yard are looked after by the yard. */
    internal fun day(start: WorldState): Round {
        val ships = start.ships.associateBy { it.id }.toMutableMap()
        val groups = start.squadrons.associateBy { it.id }.toMutableMap()
        val spares = start.shipyards.associate { it.id to it.spares }.toMutableMap()
        val notes = mutableMapOf<EntityId, SupplyNote>()
        val charges = mutableListOf<Triple<Account, Resources, EntityId>>()
        val shortages = mutableListOf<EntityId>()
        val byCarrier = start.squadrons.filter { it.carrierShipId != null }.groupBy { it.carrierShipId }
        val spent = mutableMapOf<EntityId, Resources>()
        fun account(faction: EntityId, organization: EntityId?) = start.purse(faction, organization)?.let { it.copy(balance = it.balance - (spent[it.id] ?: Resources(0, 0, 0))) }
        fun charge(bill: Bill, cause: EntityId) {
            val account = bill.account ?: return
            if (bill.cost == Resources(0, 0, 0)) return
            spent[account.id] = (spent[account.id] ?: Resources(0, 0, 0)) + bill.cost
            charges += Triple(account, bill.cost, cause)
        }
        for (fleet in start.fleets) {
            val crew = start.shipsByFleet[fleet.id].orEmpty()
            if (crew.isEmpty() || start.inBattle(fleet)) continue
            val place = place(start, fleet)
            val atBase = place == SupplySource.BASE
            // What time does by itself: shields charge, people eat.
            val served = crew.filterNot(start::inRepair)
            for (ship in served) ships[ship.id] = ship.copy(systems = ship.systems.copy(
                shields = (ship.systems.shields + SHIELDS).coerceAtMost(100), supply = if (atBase) ship.systems.supply else (ship.systems.supply - Logistics.DAILY).coerceAtLeast(0)))
            val source = source(start, fleet)
            if (source == SupplySource.PAUSED) { notes[fleet.id] = SupplyNote(start.hour, source); continue }
            val bill = Bill(account(fleet.factionId, fleet.organizationId), start.rules.unlimitedResources && fleet.factionId == start.account.factionId)
            val tenders = served.filter { it.tender }.map { it.id }
            var stock = tenders.fold(Stores()) { sum, id -> sum + ships.getValue(id).hold }
            var room = if (atBase) Int.MAX_VALUE else Logistics.THROUGHPUT * tenders.size
            var delivered = Stores(); var wanted = 0; var serviced = 0; var repaired = 0

            /** Hands out up to [goods]: at a base against payment, under way from the supply ships. */
            fun draw(goods: Stores): Stores {
                if (goods.total == 0) return goods
                wanted += goods.total
                val got = if (atBase) bill.buy(goods) else {
                    val share = if (goods.total <= room) goods else Stores((goods.munition.toLong() * room / goods.total).toInt(), (goods.fuel.toLong() * room / goods.total).toInt(), (goods.provisions.toLong() * room / goods.total).toInt())
                    Stores(minOf(share.munition, stock.munition), minOf(share.fuel, stock.fuel), minOf(share.provisions, stock.provisions)).also { stock -= it; room -= it.total }
                }
                delivered += got
                return got
            }

            // Ships first, all of them in the same proportion, so nobody starves next to a full neighbour.
            fun need(ship: Ship) = with(ship.systems) { Stores((100 - ammo) * ship.weight, (100 - fuel) * ship.weight, (100 - supply) * ship.weight) }
            val all = served.map { ships.getValue(it.id) }
            val demand = all.fold(Stores()) { sum, ship -> sum + need(ship) }
            if (source != SupplySource.NONE && demand.total > 0) {
                val local = source == SupplySource.LOCAL
                // A friendly world without a base delivers only a part of what is missing each day.
                val asked = if (local) all.fold(Stores()) { sum, ship -> sum + need(ship).let { Stores(minOf(it.munition, LOCAL * ship.weight), minOf(it.fuel, LOCAL * ship.weight), minOf(it.provisions, LOCAL * ship.weight)) } } else demand
                val got = if (local) { wanted += asked.total; bill.buy(asked).also { delivered += it } } else draw(asked)
                fun share(missing: Int, part: Int, whole: Int) = if (whole == 0) 0 else (missing.toLong() * part / whole).toInt()
                for (ship in all) {
                    val miss = need(ship).let { if (local) Stores(minOf(it.munition, LOCAL * ship.weight), minOf(it.fuel, LOCAL * ship.weight), minOf(it.provisions, LOCAL * ship.weight)) else it }
                    ships[ship.id] = ship.copy(systems = ship.systems.copy(
                        ammo = (ship.systems.ammo + share(miss.munition, got.munition, asked.munition) / ship.weight).coerceAtMost(100),
                        fuel = (ship.systems.fuel + share(miss.fuel, got.fuel, asked.fuel) / ship.weight).coerceAtMost(100),
                        supply = (ship.systems.supply + share(miss.provisions, got.provisions, asked.provisions) / ship.weight).coerceAtMost(100)))
                }
            }

            // Routine maintenance.
            var care = if (atBase) Int.MAX_VALUE else Logistics.CARE * tenders.size
            for (ship in served.map { ships.getValue(it.id) }.filter { it.wear > 0 }.sortedByDescending { it.wear }) {
                val points = minOf(ship.wear, care, if (atBase) 25 else Logistics.CARE)
                if (points <= 0) break
                val paid = draw(Stores(provisions = points * Logistics.CARE_COST)).provisions / Logistics.CARE_COST
                if (paid == 0) break
                care -= paid; repaired += paid
                ships[ship.id] = ship.copy(wear = ship.wear - paid)
            }

            // Hangars.
            val yard = if (atBase) start.shipyards.firstOrNull { it.systemId == fleet.systemId && it.factionId == fleet.factionId } else null
            for (carrier in served) for (group in byCarrier[carrier.id].orEmpty()) {
                if (!carrier.canOperateHangar) continue
                val old = groups.getValue(group.id)
                var g = old
                val spec = g.spec
                val miss = Stores((100 - g.ammo) * Logistics.squadronMunition(spec) / 100, (100 - g.fuel) * Logistics.squadronFuel(spec) / 100)
                if (miss.total > 0) {
                    if (atBase || tenders.isNotEmpty()) {
                        val got = draw(miss)
                        g = g.copy(ammo = if (miss.munition == 0) 100 else g.ammo + (100 - g.ammo) * got.munition / miss.munition, fuel = if (miss.fuel == 0) 100 else g.fuel + (100 - g.fuel) * got.fuel / miss.fuel)
                    } else {
                        // Without a base or a supply ship the carrier shares its own magazines, down to a reserve for its guns.
                        val ship = ships.getValue(carrier.id)
                        val ammo = minOf((miss.munition + ship.weight - 1) / ship.weight, (ship.systems.ammo - RESERVE).coerceAtLeast(0))
                        val fuel = minOf((miss.fuel + ship.weight - 1) / ship.weight, (ship.systems.fuel - RESERVE).coerceAtLeast(0))
                        ships[ship.id] = ship.copy(systems = ship.systems.copy(ammo = ship.systems.ammo - ammo, fuel = ship.systems.fuel - fuel))
                        g = g.copy(ammo = if (miss.munition == 0) 100 else minOf(100, g.ammo + (100 - g.ammo) * minOf(ammo * ship.weight, miss.munition) / miss.munition),
                            fuel = if (miss.fuel == 0) 100 else minOf(100, g.fuel + (100 - g.fuel) * minOf(fuel * ship.weight, miss.fuel) / miss.fuel))
                    }
                }
                if (g.damaged > 0) {
                    val hands = if (atBase || tenders.isNotEmpty()) 1 + g.maxStrength / 8 else 1
                    val ship = ships.getValue(carrier.id)
                    val fixed = if (atBase || tenders.isNotEmpty()) draw(Stores(provisions = minOf(hands, g.damaged) * 10)).provisions / 10
                        else if (ship.systems.supply > RESERVE) 1.also { ships[ship.id] = ship.copy(systems = ship.systems.copy(supply = ship.systems.supply - 2)) } else 0
                    g = g.copy(damaged = g.damaged - fixed, strength = g.strength + fixed)
                }
                if (yard != null) g = refill(g, yard.id, spares, bill)
                if (g.readiness < 100 && g.fuel >= 50 && g.ammo >= 50) g = g.copy(readiness = (g.readiness + READY).coerceAtMost(100))
                if (g != old) { groups[g.id] = g; serviced++ }
            }

            // The supply ships themselves are filled last, so that they never take from the ships they serve.
            if (atBase) for (id in tenders) {
                val ship = ships.getValue(id)
                val got = bill.buy(Logistics.CAPACITY - ship.hold)
                delivered += got; wanted += (Logistics.CAPACITY - ship.hold).total
                ships[id] = ship.copy(stores = ship.hold + got)
            } else if (tenders.isNotEmpty()) {
                var used = tenders.fold(Stores()) { sum, id -> sum + ships.getValue(id).hold } - stock
                for (id in tenders) {
                    val hold = ships.getValue(id).hold
                    val part = Stores(minOf(hold.munition, used.munition), minOf(hold.fuel, used.fuel), minOf(hold.provisions, used.provisions))
                    used -= part
                    ships[id] = ships.getValue(id).copy(stores = hold - part)
                }
            }
            charge(bill, fleet.id)
            val missing = if (source == SupplySource.NONE) all.sumOf { need(it).total } else (wanted - delivered.total).coerceAtLeast(0)
            notes[fleet.id] = SupplyNote(start.hour, source, delivered, bill.cost, missing, serviced, repaired)
            val low = served.any { ship -> ships.getValue(ship.id).systems.let { minOf(it.supply, it.ammo, it.fuel) } < LOW }
            val wasLow = served.any { ship -> ship.systems.let { minOf(it.supply, it.ammo, it.fuel) } < LOW }
            if (low && !wasLow) shortages += fleet.id
        }
        // Squadrons that stand at a base without a carrier.
        for (group in start.squadrons.filter { it.carrierShipId == null }) {
            if (!base(start, group.systemId, group.factionId)) continue
            if (group.missing == 0 && group.damaged == 0 && group.fuel == 100 && group.ammo == 100 && group.readiness == 100 && (!group.spec.piloted || group.pilots == group.maxStrength)) continue
            val yard = start.shipyards.firstOrNull { it.systemId == group.systemId && it.factionId == group.factionId }
            val bill = Bill(account(group.factionId, yard?.organizationId), start.rules.unlimitedResources && group.factionId == start.account.factionId)
            val miss = Stores((100 - group.ammo) * Logistics.squadronMunition(group.spec) / 100, (100 - group.fuel) * Logistics.squadronFuel(group.spec) / 100)
            val paid = bill.buy(miss) == miss
            val fixed = minOf(group.damaged, 1 + group.maxStrength / 8)
            var g = if (paid) group.copy(ammo = 100, fuel = 100, damaged = group.damaged - fixed, strength = group.strength + fixed, readiness = (group.readiness + READY).coerceAtMost(100)) else group
            if (yard != null) g = refill(g, yard.id, spares, bill)
            groups[g.id] = g
            charge(bill, group.id)
        }
        val world = start.copy(
            ships = start.ships.map { ships.getValue(it.id) }, squadrons = start.squadrons.map { groups.getValue(it.id) },
            fleets = start.fleets.map { fleet -> notes[fleet.id]?.let { fleet.copy(supply = it) } ?: fleet },
            shipyards = start.shipyards.map { yard -> if (spares[yard.id] == yard.spares) yard else yard.copy(spares = spares.getValue(yard.id)) })
        return Round(world, charges, shortages)
    }

    /** Lost craft come out of the depot of the yard, pilots from its reserve. Nothing appears without either of them. */
    private fun refill(group: AirGroup, yard: EntityId, spares: MutableMap<EntityId, Map<EntityId, Int>>, bill: Bill): AirGroup {
        var g = group
        val depot = spares[yard].orEmpty()
        val take = minOf(g.missing, depot[g.craftId] ?: 0)
        if (take > 0) {
            spares[yard] = (depot + (g.craftId to (depot.getValue(g.craftId) - take))).filterValues { it > 0 }
            g = g.copy(strength = g.strength + take)
        }
        if (g.spec.piloted && g.pilots < g.maxStrength) {
            val fresh = minOf(PILOTS, g.maxStrength - g.pilots)
            if (bill.pay(fresh * PILOT_COST)) g = g.copy(pilots = g.pilots + fresh)
        }
        return g
    }

    /** Supply ships that meet a war fleet without any escort do not fight. They run, and some are caught. */
    internal fun exposed(w: WorldState, fleet: Fleet): Boolean {
        if (fleet.voyage != null || w.inBattle(fleet)) return false
        val ships = w.shipsByFleet[fleet.id].orEmpty()
        if (ships.isEmpty() || ships.any { it.combatant }) return false
        if (w.battles.any { it.systemId == fleet.systemId }) return false
        // Own warships in the same orbit keep the enemy away, or fight the battle first.
        if (w.fleets.any { it.systemId == fleet.systemId && it.voyage == null && it.factionId == fleet.factionId && w.warships(it.id).isNotEmpty() }) return false
        return w.fleets.any { it.systemId == fleet.systemId && it.voyage == null && MilitaryRules.isHostileFaction(w, fleet.factionId, it.factionId) && w.warships(it.id).isNotEmpty() }
    }

    /** Fate of the supply ships of a beaten fleet. [odds] is the chance in percent that one of them is caught. */
    internal fun pursuit(w: WorldState, fleets: Set<EntityId>, source: EntityId, system: EntityId, odds: Int): Pair<List<Ship>, List<String>> {
        val lines = mutableListOf<String>()
        val ships = w.ships.mapNotNull { ship ->
            if (!ship.tender || ship.fleetId !in fleets) return@mapNotNull ship
            val rng = kotlin.random.Random(w.seed xor ship.id.value.hashCode() * 31L xor source.value.hashCode().toLong() xor w.hour)
            if (rng.nextInt(100) < odds) { lines += "${ship.name}: vom Gegner aufgebracht, Ladung verloren"; return@mapNotNull null }
            val hit = rng.nextInt(0, 13)
            lines += if (hit == 0) "${ship.name}: unbeschadet abgesetzt" else "${ship.name}: abgesetzt, Hülle −$hit"
            if (hit == 0) ship else ship.copy(condition = (ship.condition - hit).coerceAtLeast(1), systems = ship.systems.copy(engines = (ship.systems.engines - hit / 2).coerceAtLeast(20)))
                .logged(ship, w.hour, DamageCause.PURSUIT, "Auf der Flucht beschossen · ${w.system(system).name}", system, source)
        }
        return ships to lines
    }

    const val LOW = 30
    private const val SHIELDS = 60
    private const val LOCAL = 12
    private const val RESERVE = 30
    private const val READY = 12
    private const val PILOTS = 3
    private const val PILOT_COST = 60L
}

/** The account that pays for a unit of this organization. */
internal fun WorldState.purse(faction: EntityId, organization: EntityId?): Account? =
    autonomous(organization)?.let { command -> accounts.firstOrNull { it.id == command.accountId && it.factionId == faction } } ?: accountForFaction(faction)
