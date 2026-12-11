import { Editor } from "@tiptap/core";
import { PluginKey } from "@tiptap/pm/state";
import StarterKit from "@tiptap/starter-kit";
import { CharacterCount, Placeholder } from "@tiptap/extensions";
import { TaskItem, TaskList } from "@tiptap/extension-list";
import TextAlign from "@tiptap/extension-text-align";
import { Table, TableCell, TableHeader, TableRow } from "@tiptap/extension-table";
import Image from "@tiptap/extension-image";
import { Mention } from "@tiptap/extension-mention";
import {
    BackgroundColor,
    Color,
    FontFamily,
    FontSize,
    TextStyle
} from "@tiptap/extension-text-style";
import Typography from "@tiptap/extension-typography";

const Hashtag = Mention.extend({name: "hashtag"});

window.ErpTipTap = {
    Editor: Editor,
    PluginKey: PluginKey,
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
    Mention: Mention,
    Hashtag: Hashtag,
    TextStyle: TextStyle,
    FontFamily: FontFamily,
    FontSize: FontSize,
    Color: Color,
    BackgroundColor: BackgroundColor,
    Typography: Typography
};
