import { useId, useState, type FormEvent } from "react";
import { flushSync } from "react-dom";
import { Link } from "react-router";
import { formatLabel, knownFormatCodes, languageLabel } from "../../shared/lib/format";
import { FieldError } from "../../shared/ui/FieldError";
import { useCategories, usePublishers } from "./catalogApi";
import {
  knownLanguageCodes,
  maxQueryLength,
  sortOptions,
  toFilterFormValues,
  validateFilterForm,
  type CatalogFilters as AppliedFilters,
  type CatalogSearch,
  type FilterFormErrors,
  type FilterFormValues,
} from "./catalogSearch";

interface CatalogFiltersProps {
  /** Current URL search state. Remount with a new `key` when the URL changes to reset the form. */
  initial: CatalogSearch;
  onApply: (filters: AppliedFilters) => void;
}

function withCurrent(codes: readonly string[], current: string): string[] {
  return current && !codes.includes(current) ? [...codes, current] : [...codes];
}

export function CatalogFilters({ initial, onApply }: CatalogFiltersProps) {
  const [values, setValues] = useState<FilterFormValues>(() => toFilterFormValues(initial));
  const [errors, setErrors] = useState<FilterFormErrors>({});
  const categories = useCategories();
  const publishers = usePublishers();
  const id = useId();
  const fieldId = (name: keyof FilterFormValues) => `${id}-${name}`;
  const errorId = (name: keyof FilterFormErrors) => `${id}-${name}-error`;
  const priceHintId = `${id}-price-hint`;

  function update<K extends keyof FilterFormValues>(name: K, value: FilterFormValues[K]) {
    setValues((current) => ({ ...current, [name]: value }));
    if (name in errors) {
      setErrors((current) => ({ ...current, [name]: undefined }));
    }
  }

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const result = validateFilterForm(values);
    if (!result.ok) {
      // Render the messages before moving focus so the field announces its new description.
      flushSync(() => setErrors(result.errors));
      const firstInvalid = (["q", "minPrice", "maxPrice"] as const).find((name) => result.errors[name]);
      if (firstInvalid) {
        document.getElementById(fieldId(firstInvalid))?.focus();
      }
      return;
    }
    setErrors({});
    onApply(result.filters);
  }

  function describedBy(...ids: (string | false | undefined)[]) {
    const value = ids.filter(Boolean).join(" ");
    return value || undefined;
  }

  const categoryListed = categories.data?.some((category) => category.id === values.categoryId) ?? false;
  const publisherListed = publishers.data?.some((publisher) => publisher.id === values.publisherId) ?? false;

  return (
    <form className="catalog-filters" role="search" aria-labelledby={`${id}-heading`} noValidate onSubmit={handleSubmit}>
      <h2 id={`${id}-heading`}>Search and filter</h2>
      <div className="catalog-filters__grid">
        <div className="field field--wide">
          <label htmlFor={fieldId("q")}>Search books</label>
          <input
            id={fieldId("q")}
            type="search"
            value={values.q}
            maxLength={maxQueryLength}
            autoComplete="off"
            aria-invalid={errors.q ? true : undefined}
            aria-describedby={describedBy(errors.q && errorId("q"))}
            onChange={(event) => update("q", event.target.value)}
          />
          <FieldError id={errorId("q")} message={errors.q} />
        </div>

        <div className="field">
          <label htmlFor={fieldId("categoryId")}>Category</label>
          <select
            id={fieldId("categoryId")}
            value={values.categoryId}
            onChange={(event) => update("categoryId", event.target.value)}
          >
            <option value="">All categories</option>
            {categories.data?.map((category) => (
              <option key={category.id} value={category.id}>
                {category.name}
              </option>
            ))}
            {values.categoryId && !categoryListed ? <option value={values.categoryId}>Selected category</option> : null}
          </select>
          {categories.isError ? (
            <p className="field-hint">
              Categories could not be loaded.{" "}
              <button type="button" className="link-button" onClick={() => void categories.refetch()}>
                Retry
              </button>
            </p>
          ) : null}
        </div>

        <div className="field">
          <label htmlFor={fieldId("publisherId")}>Publisher</label>
          <select
            id={fieldId("publisherId")}
            value={values.publisherId}
            onChange={(event) => update("publisherId", event.target.value)}
          >
            <option value="">All publishers</option>
            {publishers.data?.map((publisher) => (
              <option key={publisher.id} value={publisher.id}>
                {publisher.name}
              </option>
            ))}
            {values.publisherId && !publisherListed ? (
              <option value={values.publisherId}>Selected publisher</option>
            ) : null}
          </select>
          {publishers.isError ? (
            <p className="field-hint">
              Publishers could not be loaded.{" "}
              <button type="button" className="link-button" onClick={() => void publishers.refetch()}>
                Retry
              </button>
            </p>
          ) : null}
        </div>

        <div className="field">
          <label htmlFor={fieldId("language")}>Language</label>
          <select id={fieldId("language")} value={values.language} onChange={(event) => update("language", event.target.value)}>
            <option value="">All languages</option>
            {withCurrent(knownLanguageCodes, values.language).map((code) => (
              <option key={code} value={code}>
                {languageLabel(code)}
              </option>
            ))}
          </select>
        </div>

        <div className="field">
          <label htmlFor={fieldId("format")}>Format</label>
          <select id={fieldId("format")} value={values.format} onChange={(event) => update("format", event.target.value)}>
            <option value="">All formats</option>
            {withCurrent(knownFormatCodes, values.format).map((code) => (
              <option key={code} value={code}>
                {formatLabel(code)}
              </option>
            ))}
          </select>
        </div>

        <div className="field">
          <label htmlFor={fieldId("minPrice")}>Minimum price (₹)</label>
          <input
            id={fieldId("minPrice")}
            type="text"
            inputMode="decimal"
            autoComplete="off"
            value={values.minPrice}
            aria-invalid={errors.minPrice ? true : undefined}
            aria-describedby={describedBy(priceHintId, errors.minPrice && errorId("minPrice"))}
            onChange={(event) => update("minPrice", event.target.value)}
          />
          <FieldError id={errorId("minPrice")} message={errors.minPrice} />
        </div>

        <div className="field">
          <label htmlFor={fieldId("maxPrice")}>Maximum price (₹)</label>
          <input
            id={fieldId("maxPrice")}
            type="text"
            inputMode="decimal"
            autoComplete="off"
            value={values.maxPrice}
            aria-invalid={errors.maxPrice ? true : undefined}
            aria-describedby={describedBy(priceHintId, errors.maxPrice && errorId("maxPrice"))}
            onChange={(event) => update("maxPrice", event.target.value)}
          />
          <FieldError id={errorId("maxPrice")} message={errors.maxPrice} />
        </div>

        <div className="field">
          <label htmlFor={fieldId("sort")}>Sort by</label>
          <select
            id={fieldId("sort")}
            value={values.sort}
            onChange={(event) => {
              const option = sortOptions.find((candidate) => candidate.value === event.target.value);
              if (option) update("sort", option.value);
            }}
          >
            {sortOptions.map((option) => (
              <option key={option.value} value={option.value}>
                {option.label}
              </option>
            ))}
          </select>
        </div>
      </div>
      <p id={priceHintId} className="field-hint">
        Prices are in rupees and inclusive, for example 499 or 499.50.
      </p>
      <div className="catalog-filters__actions">
        <button type="submit" className="button">
          Apply filters
        </button>
        <Link className="button button--secondary" to="/books">
          Reset filters
        </Link>
      </div>
    </form>
  );
}
