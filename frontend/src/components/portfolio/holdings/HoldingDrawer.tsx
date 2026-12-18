import { useEffect, useState } from 'react';
import { useForm } from 'react-hook-form';
import { toast } from 'sonner';
import { Button } from '@/components/ui/button';
import {
  Dialog,
  DialogContent,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from '@/components/ui/dialog';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import DeleteConfirmDialog from '@/components/portfolio/manage/DeleteConfirmDialog';
import { createAsset, deleteAsset, updateAsset } from '@/lib/assetApi';
import {
  formatQuantity,
  livePricedBody,
  PRICE_SOURCE_CONFIG,
  type LivePricedFormValues,
} from '@/lib/pricing';
import { validateName, validateQuantity, validateTicker } from '@/lib/validation';
import type { Asset, AssetCategory, PriceSource } from '@/types/asset';

/** What `holding` is when Add holding opened the drawer rather than a row. */
export const ADD_NEW = 'add-new' as const;

/** Inputs are strings; they become numbers only when the request is built. */
const EMPTY_FORM: LivePricedFormValues = { name: '', tickerSymbol: '', quantity: '' };

interface HoldingDrawerProps {
  /** Closed when null; open on a row to edit it, or on ADD_NEW to add one. */
  holding: Asset | null | typeof ADD_NEW;
  /** The page's own category — fixed, and the only one a holding here can have. */
  category: AssetCategory;
  /** The page's price source, which decides the field labels (PRD §4.3.3). */
  priceSource: PriceSource;
  onClose: () => void;
  /**
   * A row was written or deleted. Both the saved row and the one it replaced go
   * back, so the page can tell a holding that now needs a price from one that
   * never had one; a delete passes null for both.
   */
  onSaved: (saved: Asset | null, replaced: Asset | null) => Promise<void> | void;
}

/**
 * Add and edit a holding, on both holdings pages (PRD §4.3.4): name, the page's
 * category read-only, ticker and quantity with the labels its price source asks
 * for, then Delete and Save.
 *
 * There is no currency field and no value field — the price feed sets the
 * currency from the quote, and the value is quantity × price (PRD §4.3.3). The
 * category cannot be changed here either: each page shows one category, so
 * moving a holding between Shares and Crypto stays the manage panel's job.
 */
export default function HoldingDrawer({
  holding,
  category,
  priceSource,
  onClose,
  onSaved,
}: HoldingDrawerProps) {
  const config = PRICE_SOURCE_CONFIG[priceSource];
  const editing = holding !== null && holding !== ADD_NEW ? holding : null;
  const [saving, setSaving] = useState(false);
  const [deleting, setDeleting] = useState(false);
  const [confirmingDelete, setConfirmingDelete] = useState(false);

  const {
    register,
    handleSubmit,
    reset,
    formState: { errors },
  } = useForm<LivePricedFormValues>({ defaultValues: EMPTY_FORM });

  // the drawer stays mounted between openings, so each one re-seeds the fields:
  // the row being edited, or blank for Add holding
  useEffect(() => {
    if (holding === null) return;
    reset(
      editing
        ? {
            name: editing.name,
            tickerSymbol: editing.tickerSymbol ?? '',
            quantity: editing.quantity === null ? '' : formatQuantity(editing.quantity),
          }
        : EMPTY_FORM,
    );
  }, [holding, editing, reset]);

  async function onSubmit(values: LivePricedFormValues) {
    const body = livePricedBody(category.id, values);
    setSaving(true);
    try {
      const saved = editing ? await updateAsset(editing.id, body) : await createAsset(body);
      toast.success(editing ? 'Holding updated' : 'Holding added');
      onClose();
      await onSaved(saved, editing);
    } catch (error) {
      toast.error(error instanceof Error ? error.message : 'Could not save the holding');
    } finally {
      setSaving(false);
    }
  }

  async function confirmDelete() {
    if (!editing) return;
    setDeleting(true);
    try {
      await deleteAsset(editing.id);
      toast.success(`Deleted “${editing.name}”`);
      // the confirm goes first and the reload gives it time to unmount: two Radix
      // layers leaving in one tick can strand pointer-events:none on <body>
      setConfirmingDelete(false);
      await onSaved(null, null);
      onClose();
    } catch (error) {
      toast.error(error instanceof Error ? error.message : 'Could not delete the holding');
    } finally {
      setDeleting(false);
    }
  }

  const busy = saving || deleting;

  return (
    <>
      <Dialog open={holding !== null} onOpenChange={(open) => !open && !busy && onClose()}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle>{editing ? 'Edit holding' : 'Add holding'}</DialogTitle>
          </DialogHeader>

          <form onSubmit={handleSubmit(onSubmit)} noValidate className="space-y-4">
            <div className="space-y-2">
              <Label htmlFor="holding-name">Name</Label>
              <Input
                id="holding-name"
                placeholder="E.g., Apple, Bitcoin"
                aria-invalid={!!errors.name}
                {...register('name', { validate: validateName })}
              />
              {errors.name && <p className="text-xs text-red-600">{errors.name.message}</p>}
            </div>

            <div className="space-y-2">
              <Label htmlFor="holding-category">Category</Label>
              {/* fixed by the page, so it is shown rather than chosen. readOnly
                  and not disabled: a disabled input leaves the tab order, and the
                  category is worth reading */}
              <Input
                id="holding-category"
                value={category.name}
                readOnly
                className="bg-gray-50 text-gray-500"
              />
            </div>

            <div className="space-y-2">
              <Label htmlFor="holding-ticker">Ticker Symbol</Label>
              <Input
                id="holding-ticker"
                autoCapitalize="characters"
                placeholder={config.tickerPlaceholder}
                aria-invalid={!!errors.tickerSymbol}
                {...register('tickerSymbol', { validate: validateTicker })}
              />
              {errors.tickerSymbol && (
                <p className="text-xs text-red-600">{errors.tickerSymbol.message}</p>
              )}
            </div>

            <div className="space-y-2">
              <Label htmlFor="holding-quantity">{config.quantityLabel}</Label>
              <Input
                id="holding-quantity"
                inputMode="decimal"
                placeholder={config.quantityPlaceholder}
                aria-invalid={!!errors.quantity}
                {...register('quantity', { validate: validateQuantity })}
              />
              {errors.quantity && <p className="text-xs text-red-600">{errors.quantity.message}</p>}
            </div>

            <DialogFooter className="gap-2 sm:justify-between">
              {editing ? (
                <Button
                  type="button"
                  variant="destructive"
                  onClick={() => setConfirmingDelete(true)}
                  disabled={busy}
                >
                  Delete
                </Button>
              ) : (
                <span />
              )}
              <Button type="submit" disabled={busy}>
                {saving ? 'Saving…' : 'Save'}
              </Button>
            </DialogFooter>
          </form>
        </DialogContent>
      </Dialog>

      <DeleteConfirmDialog
        itemName={confirmingDelete && editing ? editing.name : null}
        deleting={deleting}
        onCancel={() => setConfirmingDelete(false)}
        onConfirm={confirmDelete}
      />
    </>
  );
}
