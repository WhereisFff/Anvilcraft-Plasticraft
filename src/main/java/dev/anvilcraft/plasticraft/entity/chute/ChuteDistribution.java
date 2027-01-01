package dev.anvilcraft.plasticraft.entity.chute;

import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jspecify.annotations.Nullable;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;

/** 先按实际接收能力分配每口的一组额度，再均分同种物品，余数归较低的出口。 */
final class ChuteDistribution {
    private ChuteDistribution() {
    }

    /** 容量探测不提交事务，同一容器可能同时与多个管口接触。 */
    interface Outlet {
        boolean sharesStorage(Set<Object> targets);

        int reserve(ItemResource resource, int amount, TransactionContext simulation);

        int send(ItemResource resource, int amount);
    }

    static boolean distribute(ChuteInventory inventory, List<Outlet> outlets) {
        var amounts = new LinkedHashMap<ItemResource, Integer>();
        for (int slot = 0; slot < inventory.size(); slot++) {
            var resource = inventory.getResource(slot);
            if (!resource.isEmpty()) {
                amounts.merge(resource, inventory.getAmountAsInt(slot), Integer::sum);
            }
        }
        if (outlets.size() == 1) {
            for (var entry : amounts.entrySet()) {
                int limit = Math.min(entry.getValue(), entry.getKey().getMaxStackSize());
                if (outlets.getFirst().send(entry.getKey(), limit) > 0) {
                    return true;
                }
            }
            return false;
        }
        var batches = amounts.entrySet().stream().map(entry -> new Batch(entry.getKey(), entry.getValue(), outlets)).toList();
        @Nullable Batch[] owners = new @Nullable Batch[outlets.size()];
        if (batches.size() > 1) {
            new Allocation(batches, outlets, owners).search(0, 0, null);
        }
        for (int i = 0; i < owners.length; i++) {
            var owner = owners[i];
            if (owner != null) {
                owner.assign(owners, i);
            }
        }
        for (int i = 0; i < owners.length; i++) {
            if (owners[i] == null) {
                // 先补不足一组的接收能力，剩下的出口参与负载最高的那一组均分。
                @Nullable Batch best = null;
                for (var batch : batches) {
                    if (batch.capacity[i] > 0 && (best == null || batch.load() > best.load())) {
                        best = batch;
                    }
                }
                if (best != null) {
                    best.assign(owners, i);
                }
            }
        }
        for (var batch : batches) {
            batch.balance(owners);
        }
        boolean moved = false;
        for (int i = 0; i < owners.length; i++) {
            var batch = owners[i];
            if (batch != null && batch.share[i] > 0) {
                int accepted = outlets.get(i).send(batch.resource, batch.share[i]);
                moved |= accepted > 0;
                batch.remaining -= accepted;
                batch.capacity[i] = accepted < batch.share[i] ? 0 : batch.capacity[i] - accepted;
            }
        }
        // 多个口交给同一个容器时，前面的提交可能耗尽后面预估的空间。
        for (var batch : batches) {
            for (int i = 0; i < owners.length && batch.remaining > 0; i++) {
                if (owners[i] == batch && batch.capacity[i] > 0) {
                    int accepted = outlets.get(i).send(batch.resource, Math.min(batch.remaining, batch.capacity[i]));
                    batch.remaining -= accepted;
                    moved |= accepted > 0;
                }
            }
        }
        return moved;
    }

    /** 每个出口只发一种物品。先选能送走最多组的分配，再在同种物品的出口之间均分。 */
    private static final class Allocation {
        private final List<Batch> batches;
        private final List<Outlet> outlets;
        private final boolean shared;
        private final @Nullable Batch[] owners;
        private final @Nullable Batch[] best;
        private double shipped;
        // 九格内的任意过滤组合可能产生指数级分支，限制单轮规划量，保留已找到的整轮分配。
        private int budget = 16384;

        private Allocation(List<Batch> batches, List<Outlet> outlets, @Nullable Batch[] best) {
            this.batches = batches;
            this.outlets = outlets;
            var targets = new HashSet<>();
            this.shared = outlets.stream().anyMatch(outlet -> outlet.sharesStorage(targets));
            this.owners = new @Nullable Batch[best.length];
            this.best = best;
        }

        private void search(int index, double shipped, @Nullable TransactionContext parent) {
            while (index < this.owners.length) {
                double available = 0;
                boolean accepts = false;
                for (var batch : this.batches) {
                    if (batch.remaining > 0) {
                        available += Math.min(batch.remaining, batch.suffix[index]) / (double) batch.stackSize;
                        accepts |= batch.capacity[index] > 0;
                    }
                }
                if (available == 0) {
                    break;
                }
                double upper = shipped + Math.min(available, this.owners.length - index);
                if (this.budget <= 0 || upper <= this.shipped + 1e-9) {
                    return;
                }
                if (!accepts) {
                    index++;
                    continue;
                }
                this.budget--;
                boolean offered = false;
                for (var batch : this.batches) {
                    int sent = Math.min(batch.remaining, batch.capacity[index]);
                    if (sent == 0) {
                        continue;
                    }
                    if (this.shared) {
                        // 共用容器时，后面的口必须看到前面已经占用的格子。每条分支结束时撤销试装。
                        try (var simulation = Transaction.open(parent)) {
                            sent = this.outlets.get(index).reserve(batch.resource, sent, simulation);
                            if (sent == 0) {
                                continue;
                            }
                            this.assign(index, batch, sent, shipped, simulation);
                        }
                    } else {
                        this.assign(index, batch, sent, shipped, parent);
                    }
                    offered = true;
                    if (this.shipped + 1e-9 >= upper || this.budget <= 0) {
                        break;
                    }
                }
                if (offered) {
                    return;
                }
                index++;
            }
            if (shipped > this.shipped + 1e-9) {
                this.shipped = shipped;
                System.arraycopy(this.owners, 0, this.best, 0, this.best.length);
            }
        }

        private void assign(int index, Batch batch, int sent, double shipped, @Nullable TransactionContext parent) {
            this.owners[index] = batch;
            batch.remaining -= sent;
            this.search(index + 1, shipped + sent / (double) batch.stackSize, parent);
            batch.remaining += sent;
            this.owners[index] = null;
        }
    }

    private static final class Batch {
        private final ItemResource resource;
        private final int[] capacity;
        private final int[] share;
        private int remaining;
        private int available;
        private int count;
        private final int[] suffix;
        private final int stackSize;

        private Batch(ItemResource resource, int amount, List<Outlet> outlets) {
            this.resource = resource;
            this.remaining = amount;
            this.capacity = new int[outlets.size()];
            this.share = new int[outlets.size()];
            this.stackSize = resource.getMaxStackSize();
            this.suffix = new int[outlets.size() + 1];
            int limit = Math.min(amount, this.stackSize);
            for (int i = outlets.size() - 1; i >= 0; i--) {
                try (var simulation = Transaction.openRoot()) {
                    this.capacity[i] = outlets.get(i).reserve(resource, limit, simulation);
                }
                this.suffix[i] = this.suffix[i + 1] + this.capacity[i];
            }
        }

        private double load() {
            return this.remaining > this.available ? Double.POSITIVE_INFINITY : this.remaining / (double) this.count;
        }

        private void assign(@Nullable Batch[] owners, int index) {
            owners[index] = this;
            this.count++;
            this.available += this.capacity[index];
        }

        private void balance(@Nullable Batch[] owners) {
            int left = Math.min(this.remaining, this.available);
            int active = this.count;
            while (left > 0) {
                int step = Math.max(1, left / active);
                for (int i = 0; i < owners.length && left > 0; i++) {
                    if (owners[i] != this || this.share[i] == this.capacity[i]) {
                        continue;
                    }
                    int add = Math.min(step, this.capacity[i] - this.share[i]);
                    this.share[i] += add;
                    left -= add;
                    if (this.share[i] == this.capacity[i]) {
                        active--;
                    }
                }
            }
        }
    }
}
