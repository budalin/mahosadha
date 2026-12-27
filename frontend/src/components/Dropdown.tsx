"use client";

import { Listbox, ListboxButton, ListboxOption, ListboxOptions } from "@headlessui/react";
import { Check, ChevronDown } from "lucide-react";

type DropdownProps<T extends string | string[]> = {
  id?: string;
  label: string;
  options: { slug: string; name: string }[];
  value: T;
  onChange: (value: T) => void;
  placeholder?: string;
};

export function Dropdown<T extends string | string[]>({
  id, label, options, value, onChange, placeholder = "Choose an option"
}: DropdownProps<T>) {
  const multiple = Array.isArray(value);
  const selected = options.filter(option => multiple ? value.includes(option.slug) : option.slug === value);
  const text = selected.map(option => option.name).join(", ") || placeholder;

  return <Listbox value={value} onChange={onChange} multiple={multiple} disabled={!options.length}>
    <ListboxButton id={id} type="button" className="dropdown" aria-label={`${label}: ${text}`}
      onKeyDownCapture={event => {
        // Use the listbox's Space action instead of Headless UI's Enter-to-submit.
        if (event.key === "Enter") {
          event.preventDefault();
          event.stopPropagation();
          event.currentTarget.dispatchEvent(new KeyboardEvent("keydown", {
            key: " ", bubbles: true, cancelable: true
          }));
        }
      }}>
      <span>{text}</span>
      <ChevronDown size={18} aria-hidden />
    </ListboxButton>
    <ListboxOptions className="dropdown-menu" anchor="bottom start" transition modal={false}>
      {options.map(option =>
        <ListboxOption className="dropdown-option" key={option.slug} value={option.slug}>
          <span>{option.name}</span>
          <Check size={17} aria-hidden />
        </ListboxOption>)}
    </ListboxOptions>
  </Listbox>;
}
