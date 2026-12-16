import { useEffect, useRef, useState } from 'react';
import { Controller, useForm } from 'react-hook-form';
import { RefreshCw } from 'lucide-react';
import { toast } from 'sonner';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from '@/components/ui/select';
import DeleteConfirmDialog from '@/components/portfolio/manage/DeleteConfirmDialog';
import ManageRow from '@/components/portfolio/manage/ManageRow';
import {
  createAsset,
  deleteAsset,
  fetchAssetCategories,
  fetchAssets,
  refreshPrices,
  updateAsset,
} from '@/lib/assetApi';
import { formatCurrency } from '@/lib/format';
import {
  formatPricedAt,
  formatQuantity,
  isLivePriced,
  PRICE_FAILURE_MESSAGE,
  PRICE_SOURCE_CONFIG,
} from '@/lib/pricing';
import { cn } from '@/lib/utils';
import {
  validateName,
  validateQuantity,
  validateRequiredAmount,
  validateTicker,
} from '@/lib/validation';
import type { Asset, AssetCategory, CreateAssetRequest, PriceSource } from '@/types/asset';

/**
 * Inputs are strings; they become numbers only when the request is built.
 * `value` and the ticker/quantity pair are the two forms a category can ask for;
 * only one of them is ever on screen, and only one is ever sent.
 */
interface AssetFormValues {
  name: string;
  categoryId: string;
  value: string;
  tickerSymbol: string;
  quantity: string;
}

const EMPTY_FORM: AssetFormValues = {
  name: '',
  categoryId: '',
  value: '',
  tickerSymbol: '',
  quantity: '',
};

/**
 * What a live-priced row holds and when it was last priced (PRD §4.3.7), as a
 * suffix to its category name — the same shape as LiabilityManager's
 * describeRate. A row valued by hand has no ticker and gets nothing.
 */
function describeHolding(asset: Asset): string {
  if (asset.tickerSymbol === null) return '';

  const held = ` · ${formatQuantity(asset.quantity ?? 0)} × ${asset.tickerSymbol}`;
  return asset.lastPriceUpdatedAt === null
    ? held
    : `${held} · priced ${formatPricedAt(asset.lastPriceUpdatedAt)}`;
}

/**
 * Live-priced and never priced. Its value is a true 0 — there is no price to
 * multiply the quantity by yet — but "A$0.00" reads as a bug, so say so instead.
 * A price that exists but is out of date is a different thing, and 5.7's.
 */
function isUnpriced(asset: Asset): boolean {
  return isLivePriced(asset.category) && asset.lastLivePrice === null;
}

interface AssetManagerProps {
  /** The user's preferred currency — what a new asset will be stored in. */
  currency: string;
  /** Tells the page to refetch the hero and cards. */
  onChanged: () => void;
}

/**
 * The "Manage Assets" tab: one form for add and edit, then the list.
 * No currency is sent; the backend stores the preferred currency on create and
 * leaves a row's own currency alone on update.
 */
export default function AssetManager({ currency, onChanged }: AssetManagerProps) {
  const [assets, setAssets] = useState<Asset[]>([]);
  const [categories, setCategories] = useState<AssetCategory[]>([]);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [editing, setEditing] = useState<Asset | null>(null);
  const [pendingDelete, setPendingDelete] = useState<Asset | null>(null);
  const [deleting, setDeleting] = useState(false);
  const [refreshing, setRefreshing] = useState(false);
  const formRef = useRef<HTMLFormElement>(null);

  const {
    register,
    control,
    handleSubmit,
    reset,
    resetField,
    watch,
    formState: { errors },
  } = useForm<AssetFormValues>({ defaultValues: EMPTY_FORM });

  function categoryById(id: string): AssetCategory | undefined {
    return categories.find((category) => String(category.id) === id);
  }

  /**
   * Which form the chosen category asks for: null is a typed value, STOCK or
   * CRYPTO is ticker + quantity. Read off price_source, never off the category's
   * name (PRD §4.3.3).
   */
  const priceSource: PriceSource | null = categoryById(watch('categoryId'))?.priceSource ?? null;

  /**
   * Only the form on screen has a say in whether this one is valid. The category
   * comes from the values being validated rather than from the render that
   * registered the field, so the answer is never one category out of date.
   */
  function validateFor(
    form: 'live-priced' | 'manual',
    check: (value: string) => true | string,
  ): (value: string, values: AssetFormValues) => true | string {
    return (value, values) =>
      isLivePriced(categoryById(values.categoryId)) === (form === 'live-priced')
        ? check(value)
        : true;
  }

  useEffect(() => {
    let cancelled = false;

    async function load() {
      try {
        const [loadedAssets, loadedCategories] = await Promise.all([
          fetchAssets(),
          fetchAssetCategories(),
        ]);
        if (!cancelled) {
          setAssets(loadedAssets);
          setCategories(loadedCategories);
        }
      } catch (error) {
        if (!cancelled) {
          toast.error(error instanceof Error ? error.message : 'Could not load your assets');
        }
      } finally {
        if (!cancelled) setLoading(false);
      }
    }

    load();
    return () => {
      cancelled = true;
    };
  }, []);

  /** After a save or delete: the list here, and the hero and cards on the page. */
  async function refresh() {
    try {
      setAssets(await fetchAssets());
    } catch (error) {
      toast.error(error instanceof Error ? error.message : 'Could not reload your assets');
    }
    onChanged();
  }

  function startEdit(asset: Asset) {
    setEditing(asset);
    reset({
      name: asset.name,
      categoryId: String(asset.category.id),
      value: asset.manualValue === null ? '' : String(asset.manualValue),
      tickerSymbol: asset.tickerSymbol ?? '',
      // formatQuantity, not String: a dust holding stringifies as "1e-7", which
      // validateQuantity would then refuse to save back
      quantity: asset.quantity === null ? '' : formatQuantity(asset.quantity),
    });
    formRef.current?.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
  }

  /**
   * Changing category can swap one form for the other. When it does, whatever was
   * typed into the form you just left goes with it — a hidden value that still
   * ends up in the request is the kind of bug nobody can see. Moving between two
   * categories that share a form (Savings to Property) keeps what you typed.
   */
  function changeCategory(nextId: string, onChange: (id: string) => void) {
    onChange(nextId);
    if ((categoryById(nextId)?.priceSource ?? null) !== priceSource) {
      // blank, not the default: mid-edit the default is the row being edited, and
      // restoring its old ticker is the opposite of clearing
      resetField('value', { defaultValue: '' });
      resetField('tickerSymbol', { defaultValue: '' });
      resetField('quantity', { defaultValue: '' });
    }
  }

  function cancelEdit() {
    setEditing(null);
    reset(EMPTY_FORM);
  }

  async function onSubmit(values: AssetFormValues) {
    const category = categoryById(values.categoryId);
    if (!category) return;

    // the category picks the shape: the backend refuses a value on a live-priced
    // row and a ticker on a manual one, so never send both
    const body: CreateAssetRequest = isLivePriced(category)
      ? {
          name: values.name.trim(),
          categoryId: category.id,
          // stored upper-cased either way; doing it here means the row reads back
          // as what was sent
          tickerSymbol: values.tickerSymbol.trim().toUpperCase(),
          quantity: Number(values.quantity.trim()),
        }
      : {
          name: values.name.trim(),
          categoryId: category.id,
          manualValue: Number(values.value.trim()),
        };
    setSaving(true);
    try {
      if (editing) {
        await updateAsset(editing.id, body);
        toast.success('Asset updated');
      } else {
        await createAsset(body);
        toast.success('Asset added');
      }
      setEditing(null);
      reset(EMPTY_FORM);
      await refresh();
    } catch (error) {
      toast.error(error instanceof Error ? error.message : 'Could not save the asset');
    } finally {
      setSaving(false);
    }
  }

  /**
   * Prices every share and crypto holding the user owns (5.3). The response's
   * `assets` covers only the live-priced rows, so the list is refetched whole
   * rather than patched from it, which also refreshes the hero and the cards.
   */
  async function onRefreshPrices() {
    setRefreshing(true);
    try {
      const { assets: covered, failures } = await refreshPrices();
      await refresh();

      const priced = covered.length - failures.length;
      if (failures.length === 0) {
        toast.success(`Priced ${priced} ${priced === 1 ? 'holding' : 'holdings'}`);
      } else {
        // name every holding that missed out, and why: an unknown ticker is the
        // user's own typo to fix, the other reasons are ours
        toast.warning(`Priced ${priced} of ${covered.length} holdings`, {
          description: (
            <ul>
              {failures.map((failure) => (
                <li key={failure.assetId}>
                  {failure.tickerSymbol}: {PRICE_FAILURE_MESSAGE[failure.reason]}
                </li>
              ))}
            </ul>
          ),
        });
      }
    } catch (error) {
      toast.error(error instanceof Error ? error.message : 'Could not refresh prices');
    } finally {
      setRefreshing(false);
    }
  }

  async function confirmDelete() {
    if (!pendingDelete) return;
    setDeleting(true);
    try {
      await deleteAsset(pendingDelete.id);
      toast.success(`Deleted “${pendingDelete.name}”`);
      if (editing?.id === pendingDelete.id) cancelEdit();
      setPendingDelete(null);
      await refresh();
    } catch (error) {
      toast.error(error instanceof Error ? error.message : 'Could not delete the asset');
    } finally {
      setDeleting(false);
    }
  }

  // editing shows the row's own currency, so an old USD row never reads as AUD
  const valueCurrency = editing ? editing.currency : currency;
  // nothing to refresh until there is a live-priced holding to refresh
  const hasLivePriced = assets.some((asset) => isLivePriced(asset.category));

  return (
    <div className="space-y-6">
      <form ref={formRef} onSubmit={handleSubmit(onSubmit)} noValidate className="space-y-4">
        <div
          className={cn(
            'grid gap-4',
            priceSource ? 'md:grid-cols-2 lg:grid-cols-4' : 'md:grid-cols-3',
          )}
        >
          <div className="space-y-2">
            <Label htmlFor="asset-name">Asset Name</Label>
            <Input
              id="asset-name"
              placeholder="E.g., Savings Account, Company Stock"
              aria-invalid={!!errors.name}
              {...register('name', { validate: validateName })}
            />
            {errors.name && <p className="text-xs text-red-600">{errors.name.message}</p>}
          </div>

          <div className="space-y-2">
            <Label htmlFor="asset-category">Asset Type</Label>
            <Controller
              name="categoryId"
              control={control}
              rules={{ required: 'Choose an asset type' }}
              render={({ field }) => (
                <Select
                  value={field.value}
                  onValueChange={(next) => changeCategory(next, field.onChange)}
                >
                  <SelectTrigger id="asset-category" aria-invalid={!!errors.categoryId} onBlur={field.onBlur}>
                    <SelectValue placeholder="Select an asset type" />
                  </SelectTrigger>
                  <SelectContent>
                    {categories.map((category) => (
                      <SelectItem key={category.id} value={String(category.id)}>
                        {category.name}
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
              )}
            />
            {errors.categoryId && (
              <p className="text-xs text-red-600">{errors.categoryId.message}</p>
            )}
          </div>

          {priceSource ? (
            <>
              <div className="space-y-2">
                <Label htmlFor="asset-ticker">Ticker Symbol</Label>
                <Input
                  id="asset-ticker"
                  autoCapitalize="characters"
                  placeholder={PRICE_SOURCE_CONFIG[priceSource].tickerPlaceholder}
                  aria-invalid={!!errors.tickerSymbol}
                  {...register('tickerSymbol', {
                    validate: validateFor('live-priced', validateTicker),
                  })}
                />
                {errors.tickerSymbol && (
                  <p className="text-xs text-red-600">{errors.tickerSymbol.message}</p>
                )}
              </div>

              <div className="space-y-2">
                <Label htmlFor="asset-quantity">
                  {PRICE_SOURCE_CONFIG[priceSource].quantityLabel}
                </Label>
                <Input
                  id="asset-quantity"
                  inputMode="decimal"
                  placeholder={PRICE_SOURCE_CONFIG[priceSource].quantityPlaceholder}
                  aria-invalid={!!errors.quantity}
                  {...register('quantity', {
                    validate: validateFor('live-priced', validateQuantity),
                  })}
                />
                {errors.quantity && (
                  <p className="text-xs text-red-600">{errors.quantity.message}</p>
                )}
              </div>
            </>
          ) : (
            <div className="space-y-2">
              <Label htmlFor="asset-value">Value ({valueCurrency})</Label>
              <Input
                id="asset-value"
                inputMode="decimal"
                placeholder="E.g., 5000.00"
                aria-invalid={!!errors.value}
                {...register('value', {
                  validate: validateFor('manual', validateRequiredAmount),
                })}
              />
              {errors.value && <p className="text-xs text-red-600">{errors.value.message}</p>}
            </div>
          )}
        </div>

        <div className="flex gap-2">
          <Button type="submit" disabled={saving} className="flex-1">
            {saving ? 'Saving…' : editing ? 'Save changes' : 'Add Asset'}
          </Button>
          {editing && (
            <Button type="button" variant="outline" onClick={cancelEdit} disabled={saving}>
              Cancel
            </Button>
          )}
        </div>
      </form>

      {hasLivePriced && (
        <div className="flex justify-end">
          <Button
            type="button"
            variant="outline"
            size="sm"
            onClick={onRefreshPrices}
            disabled={refreshing}
          >
            <RefreshCw className={cn(refreshing && 'animate-spin')} />
            {refreshing ? 'Refreshing…' : 'Refresh Live Prices'}
          </Button>
        </div>
      )}

      {loading ? (
        <p className="py-6 text-center text-sm text-gray-400">Loading…</p>
      ) : assets.length === 0 ? (
        <p className="py-6 text-center text-sm text-gray-500">No assets added yet.</p>
      ) : (
        <ul className="divide-y divide-gray-100 rounded-lg border border-gray-200">
          {assets.map((asset) => (
            <ManageRow
              key={asset.id}
              name={asset.name}
              detail={asset.category.name + describeHolding(asset)}
              amount={
                isUnpriced(asset)
                  ? 'Not priced yet'
                  : formatCurrency(asset.displayValue, asset.displayCurrency)
              }
              muted={isUnpriced(asset)}
              nativeAmount={
                !isUnpriced(asset) && asset.currency !== asset.displayCurrency
                  ? formatCurrency(asset.value, asset.currency)
                  : undefined
              }
              isBeingEdited={editing?.id === asset.id}
              onEdit={() => startEdit(asset)}
              onDelete={() => setPendingDelete(asset)}
            />
          ))}
        </ul>
      )}

      <DeleteConfirmDialog
        itemName={pendingDelete?.name ?? null}
        deleting={deleting}
        onCancel={() => setPendingDelete(null)}
        onConfirm={confirmDelete}
      />
    </div>
  );
}
