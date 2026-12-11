import { Editor } from "@tiptap/core";
import StarterKit from "@tiptap/starter-kit";
import { CharacterCount, Placeholder } from "@tiptap/extensions";
import { TaskItem, TaskList } from "@tiptap/extension-list";
import TextAlign from "@tiptap/extension-text-align";
import { Table, TableCell, TableHeader, TableRow } from "@tiptap/extension-table";
import Image from "@tiptap/extension-image";
import { Mention } from "@tiptap/extension-mention";

window.ErpTipTap = {
    Editor: Editor,
    StarterKit: StarterKit,
    CharacterCount: CharacterCount,
    Placeholder: Placeholder,
    TaskItem: TaskItem,
    TaskList: TaskList,
    TextAlign: TextAlign,
    Table: Table,
    TableCell: TableCell,
    TableHeader: TableHeader,
    TableRow: TableRow,
    Image: Image,
    Mention: Mention
};
