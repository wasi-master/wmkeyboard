/**
 * The short-link code list, parsed. Its own module because the list is about
 * 100 KB of text: a page that only sometimes needs it imports this lazily
 * (`await import('./link-codes')`) and pays for it only then.
 *
 * The file lives with the app, which bundles it as an asset, because F-Droid
 * deletes docs/ before building. See short-links.ts.
 */
import text from '../../../app/src/main/link-codes.txt?raw';
import { parseTable } from './short-links';

export const LINK_CODES = parseTable(text);
