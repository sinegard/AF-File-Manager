# Changelog

This file records the user-visible changes in AF File Manager releases.

## [0.55.0] - 2026-12-28

- Cancelling Wi-Fi Direct setup now releases the unfinished connection. AF also retries briefly when Android is still closing a previous session.
- Tap AF Receive in Quick Settings to turn receiving on or off. You still approve each sender. Find nearby devices opens over the app you’re sharing from.
- When the receiving phone or group uses a password, enter it and compare the short codes on both phones. QR codes and full invitations still work.
- Tap the bookmark in a password field to remember or forget that password.

## [0.54.0] - 2026-12-21

- Add the AF Receive tile to Quick Settings to start Wi-Fi Direct reception. You still decide who can send you files.
- From the Android share menu, find nearby devices, open a file in AF or use the usual phone-to-phone transfer screen.
- You can now remember a password you enter for receiving files or hosting a group. The two settings are separate. Uncheck the box to forget a password.
- AF handles transfers more reliably when a device has more than one network address. It also gives the receiver more time to resolve a name conflict after the last byte arrives.
- Large transfers use less buffering. We also improved certificate compatibility on older Android versions.
- The option to share your profile photo is now just below the slider for simultaneous transfers.

## [0.53.0] - 2026-12-20

- If a file with the same name is already in your receiving folder, you can edit the suggested name, replace the existing file or skip it. The rest of the transfer can continue.
- Fixed a problem that prevented some phones from starting an encrypted transfer when using certain regional date formats.
- On Android 10 and newer, scan the temporary group's QR code to join over Wi-Fi Direct without waiting for nearby phones to appear. The receiving phone still asks you to approve the sender.
- Group sharing now starts in the background service and can retry a failed connection without disconnecting everyone else.
- Transfer history shows shared group pictures and photos people choose to share. Private photos stay on your phone.
- AF explains when a selection exceeds the transfer limit or a protected Android folder can't be read. You can adjust the selection without starting over.

## [0.52.0] - 2026-12-15

- Update AF on both phones before sending files. Direct transfers and group messages now use encrypted connections. Scan a new QR code to pair. The receiving phone still asks before accepting a sender.
- Transfer history skips empty sessions and keeps up to 30,000 chat messages. Tap the initials to choose a photo that stays on your phone. Groups use their shared picture.
- Group transfers show who sent each file or message. Selected files and contacts are easier to tell apart, and you can now select more than 1,000 contacts across pages.
- Sync checks both versions before replacing a file. Repeating **Keep both** no longer creates extra copies of the same two versions.
- AF checks the working copy before saving to another app and keeps the original for recovery if the provider fails. Moving folders to and from Trash across drives now verifies each file before removing its source.
- Cancelling a transfer no longer cancels the next selection. Background services now stop when Android reports a time limit.
- AF cleans up its own abandoned transfer and export copies the next time it starts. Active jobs, unsaved edits and files shared with other apps are left alone.
- **Analyze → Device cleanup → Temporary files** lists old download fragments, temporary files and known metadata or thumbnail caches. Review the list before moving anything to Trash. Files that changed since the scan are skipped.
- Files moved to Trash from another local volume can now be restored there. If the original name is taken, AF keeps both files.

## [0.51.0] - 2026-12-07

- Open SFTP folders in separate tabs, on the same server or on different servers. Use **+** for the current folder or **Connect** in the tab menu for another saved server.
- In **More → Appearance**, hide the **File locations** heading or move the folder navigation and action bars to the bottom.
- If Android blocks the final save of an incoming file, choose **Open Android system files** in the receive-folder menu and grant access to the same folder. Your file-type folders can stay where they are.
- A manual phone-receive session can stay open in the background between transfers. Use **Stop receiving** when you’re done.

## [0.50.0] - 2026-11-30

- Syncthing’s `.stignore` opens directly in the text editor. Use **Text editor** in the preview menu for unrecognized text files, including files you want to edit and save back over SFTP.
- Holding a file or folder near the edge of a list or grid selects just that item. Hold and drag to select a range.
- Phone-sharing instructions are at the top, and **Connect phones** is above the group section. Paste a group code in the field, and find the member count on **Manage devices**, above the receive folder.
- The turquoise launcher icon now has a curved green tab.

## [0.49.0] - 2026-11-19

- A new launcher icon: a turquoise folder with two angled cutouts.
- Send, Receive, and Group use the same button layout. Pairing starts with the code and QR options, and longer labels still fit at larger text sizes.
- Nearby discovery no longer exposes the pairing code. Before a sender can write any files, you must approve them on the receiving phone. Update both phones for the new approval flow.
- Receive to a folder on an SD card or USB drive. Changing the save location during a transfer applies to files that have not started saving; completed files stay where they are.
- Share larger batches: up to 30,000 files with a compatible receiver, within the transfer's folder and metadata limits. Selections are no longer silently cut off.
- Send authorized files from Shizuku locations and select system apps or contacts from the sharing picker. Contact search and browsing go beyond the first 1,000 entries.
- Phone receiving now uses Android's connected-device service. If the service stops, AF clears the old session and keeps completed files available. The original device-specific reports in #215 and #276 remain open.

## [0.48.0] - 2026-11-10

- The Share button stays visible when you select several files in local folders or Quick locations.
- The phone-to-phone picker puts the storage filter next to sorting, shows the selected count only on the next action, and keeps paging controls readable at larger text sizes.
- In both receiving and group settings, the simultaneous-file control is now below session duration.
- If the receiving phone denies the final save for one file, the other files can still finish. The failed file remains marked as failed.
- The receiving screen can open an installed manufacturer's sharing app. If Android provides no launchable entry, AF shows where to look in system settings.

The original HONOR save failure in #215 and the idle disconnect in #276 are still under investigation.

## [0.47.0] - 2026-10-29

- New vault files use streaming encryption instead of holding a whole file in memory. Older vaults remain readable with a safe memory check and are never rewritten automatically.
- File operations no longer borrow unrelated temporary files or follow a selected symbolic link into other data. Keep both also respects broken-link name reservations.
- FTPS checks the system certificate trust chain before sending login details.
- FTP creation and recursive deletion also work with servers that do not support MLST. Missing paths are no longer listed as empty files by AF sharing.
- Temporary web, FTP and WebDAV sharing reject symbolic-link paths before resolving them, protecting unselected files.
- Failed FTP/SFTP replacements keep the previous server version, and rename conflicts no longer replace a different file. SMB replacement uses the server's atomic rename instead of deleting first.
- Privileged moves verify the published copy before removing source files. Newly added or changed source data is kept; copy and move also honor pause and cancellation while streaming.
- A failed privileged document save keeps its original recovery copy if another file or folder appears at the destination.
- Root and Shizuku saves preserve the existing file's owner, permissions and security label. New copies use restricted permissions rather than becoming world-writable.
- Privileged reads wait for the complete file on older Android versions. Local editor saves also preserve existing permissions, and fast typing no longer competes with stale editor updates.
- SD cards on Android 8–10 can use Android's folder permission when direct access is read-only. Their browser shares selection, Copy more, copy, move, conflict choices and verified recovery with local and server locations. Revoked access asks for permission again instead of using stale access.
- Narrow folder toolbars, trash cards and long headings keep their controls readable. Entering selection mode no longer shifts file rows under a held finger.
- The storage-permission message uses the full available width, leaving room to browse on narrow screens without that permission.
- Dialog actions adapt to the keyboard and larger text. Failed connections show their error instead of leaving it below the saved profiles.
- Navigation uses two rows only when larger text cannot fit in one. System bars in dialogs follow the selected theme too.
- Passphrase forms on Android 8–10 keep their fields and actions reachable while the keyboard is open.
- Password fields use the keyboard's password mode with autocorrect disabled. ZIP creation also masks the password.
- Local copy and move remember their options separately. Confirmation can be switched off for non-overwriting choices and restored in More → Operations; each transfer still creates a fresh recovery plan.
- Refreshing from a folder menu keeps the current list or grid position, including loaded pages in Quick locations.
- Media thumbnails use the actual displayed size and retain more detail when cropped, without increasing the cache limits.
- Tiny source images are not inflated into large cached bitmaps. The same cache budget now also accounts for bitmap keys and source metadata.
- Swiping between pictures has a short transition; zoomed images still pan without switching files.
- Audio and video keep their playback position and settings when the screen rotates. Paused media stays paused.
- Player controls sit at the bottom. Audio artwork fits landscape screens instead of pushing controls out of view.
- Opening a preview that does not accept text dismisses a keyboard left over from the editor.
- Phone-sharing windows survive screen recreation without changing the session duration or connection limits.
- The sending picker shares storage and folder filters with Quick locations. A long press on Open storage opens Android's file picker, and browsing another folder keeps the existing selection.
- Receiving can prepare separate folders by file type after showing a preview. Sharing actions are aligned, and the group QR code has an explicit show/hide control.
- Wi-Fi, hotspot and Wi-Fi Direct controls open the phone's system settings, with fallbacks for unsupported settings pages.
- Exported transfer diagnostics include the app's actual storage permissions, the precise failed copy stage and available Android process-exit codes. The remaining device-specific transfer reports are still under investigation.

## [0.46.0] - 2026-10-20

- Removed the local terminal's read/write lock contention, which could delay each keystroke while waiting for output.
- Renaming a file keeps the current list or grid position instead of jumping during a partial refresh.
- File menus and selection bars follow the same Visible features choices. Per-file menus stay hidden while a selection is active.
- Grid columns can be set separately for portrait and landscape. Automatic dual-pane layout can be switched off.
- Folder addresses can be edited directly. Android document-provider locations still require the normal folder permission.
- Copy path produces single-line, quoted POSIX arguments without changing AF's file clipboard. Document-provider items offer a reusable URI instead.
- The text editor recognizes lyrics, subtitles and common shell configuration files. Unsupported previews have a direct Open with button.
- Image double-tap zoom animates around the tapped point and can be interrupted by a new gesture.
- Media editing adds MKV, MOV, MP3, FLAC and WMA output, reverse playback and audio cleanup, using the existing preview and Save As workflow. Available encoding choices are shown before preparing a copy; originals are not changed.
- Added configurable standard home-screen widgets for storage, cleanup, sharing, files, search, photos and media controls. Video widgets open the existing player rather than playing inside the widget.
- Phone groups support clearer receiver information, retrying one failed file and sharper group pictures while keeping older clients compatible.
- Installed-app filters and information are easier to reach. Opening a file inside an archive preserves the archive's folder and return position.

## [0.45.2] - 2026-10-14

- Includes the media, thumbnail, browsing and transfer improvements listed for 0.45.0 below, and the Android 8 export fix.
- Corrected the Clear action in every generated language pack so it describes emptying or removing data, rather than "clear" as an adjective.
- Phone-pairing buttons now move onto another line when translated labels or larger text need more room.
- Send and Receive buttons also keep whole labels at larger text sizes.
- German Send and Receive buttons use more natural wording.

## [0.45.1] - 2026-10-14 (unpublished)

- Includes the media, thumbnail, browsing and transfer improvements listed for 0.45.0 below.
- Fixed optimized media exports on Android 8 without disabling the app's other optimizations.

Final language checks found an incorrectly translated Clear action. This version was not published; the corrected labels are included in 0.45.2.

## [0.45.0] - 2026-10-13 (unpublished)

The final checks found an Android 8 media-export problem. This version was not published; the correction is included in 0.45.2.

- Trim and crop video, extract or trim audio, adjust speed, pitch and volume, and prepare MP4, M4A, WAV or GIF copies. Audio tags and cover art can be edited before saving to a phone or connected server. Originals stay unchanged; available resolution depends on the device, and smaller files can lose quality.
- Thumbnails now use a bounded private disk cache. Reopening a folder can reuse them; moving, renaming or deleting a file clears its old thumbnail.
- Receiving files has a verified copy fallback when the normal final rename fails. Transfer progress distinguishes preparation, copying and indexing, and completed errors stay available to review.
- File pickers support hidden items and previews more consistently. Installed apps have an information view and clearer filters; unlocked archives remember their password for that session.
- Local HTML and MHT previews support bounded offline resources and text selection without enabling scripts or network access.
- Sharing pictures can be cropped before use. Phone groups offer clearer receiving-folder and limited parallel-transfer settings, with an option to hide your own row only on your screen.
- Fixed translated dialog titles and crop controls at large text sizes. GIF and MP4 keep independent frame-rate and resolution choices instead of applying hidden settings from another format.
- Fixed WAV extraction from videos carrying container metadata. Export errors are brought into view instead of remaining above the scrolled settings.
- GIF creation handles audio continuing beyond the last video frame. Active transfers show their status before the first payload bytes arrive.
- Save As keeps its actions available while the keyboard is open on older Android versions.
- Save As waits for its folder listing before enabling Save, and does not allow saving into an unreadable folder.
- Dialogs stay clear of system bars, and app information can be scrolled instead of cutting off its final details.
- Fixed the untranslated minimum Android API label in app information. Moving from file selection to phone pairing no longer carries over the search field's keyboard focus.
- Phone-sharing search keeps a scrollable results area when the keyboard and wrapped buttons leave little screen space.

## [0.44.3] - 2026-10-07

- Includes the phone-to-phone recovery, private diagnostics and language fixes prepared for 0.44.0 below.
- Closing LAN sessions or losing a client connection no longer crashes the Web, FTP or WebDAV request worker.

## [0.44.2] - 2026-10-07 (unpublished)

Related connection-error paths in FTP and WebDAV still needed protection. This draft was not published; the fixes are included in 0.44.3.

- Includes the phone-to-phone recovery, private diagnostics and language fixes prepared for 0.44.0 below.
- Stopping a LAN session with pending connections no longer crashes AF.

## [0.44.1] - 2026-10-07 (unpublished)

The final check caught a LAN shutdown race. This draft was not published; the fix is included in 0.44.2.

- Includes the phone-to-phone recovery, private diagnostics and language fixes prepared for 0.44.0 below.
- LAN session status messages now follow the selected interface language too.

## [0.44.0] - 2026-10-07 (unpublished)

The final check found a remaining mixed-language LAN status message. This draft was not published; the correction is included in 0.44.1.

- Phone-to-phone transfers recover from a lost reply without sending a second copy of an already received file. Recovery waits for the receiver's actual status instead of cancelling too early.
- Cancelling a transfer and clearing its history no longer crashes the app. Storage and permission errors are shown without repeatedly uploading the same file.
- Optional transfer diagnostics help identify receiving errors. They are off by default, stay inside AF, and exclude file names, paths, content and connection credentials. Sharing a report is your choice.
- Fixed mixed-language labels in Visible features, file creation and Trash errors, system choosers and background-service notifications. These now follow the selected AF language.

## [0.43.2] - 2026-10-05

- Leaving a phone group now disconnects only that member. Other members stay connected, and removed members can no longer use their old session to access or upload files.
- Receiving buttons line up on small screens. Group setup includes a name, an optional picture, a temporary password and a session duration; transfer history shows the group name.
- Quick Locations keeps its storage selector fixed while folder shortcuts scroll. Opening a folder shows only that category's direct files, and Back restores the previous list position.
- Cleanup continues past individual failures and protected duplicates. It keeps a last copy by default, with an explicit choice to move all selected copies to Trash.
- Copying, moving, renaming, restoring and receiving files now updates Android's file index, so other apps see the changes too. Stored APK names no longer use stale index entries.
- Replacing a file keeps the previous destination until the new copy is complete. Local and WebDAV operations reject overlapping paths and preserve recoverable files when an operation fails.

## [0.43.1] - 2026-10-05 (unpublished)

- Prepared the changes included in 0.43.2. The Linux test host rewrote its virtual network address, causing three group tests to fail; no APK was released.

## [0.43.0] - 2026-10-05 (unpublished)

- Prepared the changes included in 0.43.2. The release was not published because three group tests failed on the Linux build host; no APK was released.

## [0.42.0] - 2026-10-01

- Show or hide optional tools and navigation buttons individually. Settings are grouped into collapsible sections, and active work keeps its controls available.
- Nextcloud accounts now appear under Cloud, with open, edit and remove actions. Returning from browser authorization keeps the AF login dialog available.
- File pickers share navigation, search, filtering and sort controls. The external-app picker leaves its caller visible and still respects app locking and read-only grants.
- Quick Locations can filter by internal, USB or SD storage, show indexed media folders, and separate user and system apps. Android 8/9 category pages no longer repeat the first results.
- Phone groups remember their name, send one selection to multiple members, and provide per-device message blocking and removal. Transfer selection survives switching categories; file details support folder navigation and cancelling an individual file.
- Protected and system media open through private preview copies without exposing the device root. Players handle preparation errors safely, and temporary copies are removed when their preview closes.
- Storage analysis shows each mounted volume with its icon and usage. The all-storage action appears only while removable storage is connected.
- Recent-file actions include clearer icons and selection states. Short forms use their available width, long connection names leave room for their actions, and open popups follow language and text-direction changes.

## [0.41.2] - 2026-09-22

- Quick Tunnel now connects to the same private interface used by the running AF Web session instead of an unused loopback socket, preventing gateway errors.
- Includes the Nextcloud, direct phone groups, Wi-Fi Direct, transfer recovery, recent-file, scaling, cleanup and protected-preview changes prepared for the unpublished 0.41.1 candidate.

## [0.41.1] - 2026-09-22 (unpublished)

- Connect a Nextcloud account through its browser authorization flow and keep the resulting app password protected by Android Keystore.
- Create phone groups of up to ten members. The organizer maintains the member list while files move directly between the selected sender and recipient, and Wi-Fi Direct is available as an explicit offline pairing route.
- Large phone-to-phone transfers retry transient interruptions and keep the session alive on older Android versions; the Android 8 to Android 15 path is covered with a 30 MB streamed transfer.
- Share an AF Web session outside the local network through an optional Cloudflare Quick Tunnel. The component is built into AF File Manager, requires no second app or Cloudflare account, and keeps the existing one-time access code.
- Recent files separate added and opened activity, offer search, date and sort controls, and use the standard AF file actions. Dialog and popup scaling now follows the selected interface scale throughout the app.
- Cleanup can delete selections larger than ten items without launching another analysis. Protected-file media previews use content descriptors compatible with Root and Shizuku staging.

## [0.40.0] - 2026-09-18

- Remote connections can create a file or folder through the same choice used for local storage. Saved cloud/document locations can be renamed or removed without deleting their files.
- Android's Back action follows the browser's Up/Back path in protected storage, document-provider locations and Trash instead of unexpectedly returning home.
- Choose a 75–125% interface scale, and see file sizes with two decimal places. Transfer details show measured speed and an estimated remaining time when enough data is available.
- Phone-to-phone transfer details have list and grid views. Selecting a discovered device starts the existing pairing flow, and large Android-picked files can stream without an extra cached copy.
- Animated GIF and WebP previews play on Android 9 and newer. APK, APKS, APKM and XAPK contents can be browsed as read-only folders; AF does not edit or re-sign app packages.
- Local transfer history can reopen a completed file that is still available. Copying and LAN transfer paths use bounded larger buffers to reduce overhead.

## [0.39.0] - 2026-09-15

- Phone-to-phone sharing can stream large Android-picked files without first duplicating them in app cache, queue another batch during the same connection, cancel one file without stopping the rest, and pick contacts directly inside AF.
- Nearby AF receivers can be found on the private Wi-Fi network without scanning a QR code. Receive sessions can run until manually stopped or disconnect after a selected 5–120 minute duration, and the transfer receipt has a compact status summary.
- FTP and WebDAV sharing can optionally allow anonymous access while still respecting read-only mode. The app makes the unencrypted, password-free LAN exposure explicit before use.
- Transfer history keeps bounded sent and received results, restores previews only when the local file is still verifiably available, and keeps Close separate from Disconnect.
- Filter controls wrap on narrow screens, stale background-playback notifications are removed explicitly, and cloud-provider locations now state that Android grants only the selected folder rather than implying whole-account access.
- ZIP and TAR.GZ creation can use a maximum output size. AF applies the strongest supported compression and keeps no incomplete archive when the requested limit cannot be reached.
- Honor, Huawei and Samsung devices now expose a cloned-app files shortcut. Owner-profile folders open normally; storage isolated in another Android profile opens through active Root or Shizuku access instead of being presented as an ordinary readable folder.
- Large phone-to-phone uploads use a bounded 1 MiB streaming buffer and less frequent UI progress work. This improves the transfer path without claiming a fixed speed that the phones and Wi-Fi link cannot guarantee.

## [0.38.0] - 2026-09-13

- The fast scroller stays visible for the entire drag and starts its hide delay only after the finger is released.
- Extending a PDF text selection now previews handle movement locally and performs the expensive native text lookup once, after the drag ends.
- Phone-to-phone sharing adds bounded transfer history, filter and sort controls, clearer transfer controls, and keeps the current file list reachable after a connection ends.
- File operations update large-copy progress without flooding the UI and expose consistent operation controls across local and remote browsers.
- Root and Shizuku cleanup can list running user apps with measured memory use and explicitly stop a selected app after confirmation.

## [0.37.1] - 2026-09-12

- Preview deletion confirmation now counts the selected file and shows its actual size instead of an empty summary.

## [0.37.0] - 2026-09-12

- Trash can now keep files forever or remove them after 1, 3, 7, 14, 30, 60 or 90 days. Large selections continue past stale entries, and the folder refreshes after deletion instead of leaving removed files on screen.
- Search can optionally match file extensions or text inside bounded text and code files. Ordinary name searches remain lightweight and do not read file contents.
- Deletable files can be removed from the preview menu after confirmation, whether they came from local storage, Trash, a document provider, a remote connection or protected storage.
- Cleanup lists can select every empty folder and use the same temporary fast scroller as other long lists. The scroller now gets out of the way shortly after scrolling stops.
- Android 8 and 9 have an additional removable-storage fallback for SD cards and USB drives exposed through app-specific external directories.

## [0.36.0] - 2026-09-11

- Emptying Trash now also removes interrupted copies, orphaned payloads and damaged Trash metadata that could previously remain hidden while continuing to occupy app data. The cleanup action stays available when only this hidden residue remains.
- Trash moves, restores and permanent deletion are serialized so a cleanup cannot catch a file halfway through another Trash operation. Failed moves clean up their temporary copy where possible and keep recoverable data visible.
- Hold a word directly on a PDF page to select it, drag either handle to extend the selection, and copy it. Two-finger zoom keeps the point between the fingers in place while preserving ordinary one-finger scrolling. Trash grid cards keep long names and restore/delete actions aligned.

## [0.35.0] - 2026-09-08

- Wallpaper, background colors and card transparency now carry through file browsers, Quick locations, trash and other AF windows. Transparent cards no longer leave a shadow behind. Wallpaper shading has its own adjustment.
- Custom themes have separate colors for menus/dialogs and controls. Changing an accent no longer changes the card color you chose. Menu transparency is optional, and text contrast follows its background.
- Add more files while a phone-to-phone transfer is running. Both phones show queued files, and sent and received files share one reopenable list. X and Close hide the window; a separate Disconnect ends the session, with confirmation if files are still transferring. Interrupted batches and temporary sending copies are cleaned up without deleting originals.
- Paired phones can exchange short session-only messages, with clear participant labels beside sent and received content. Messages are not saved after disconnecting.
- APK, APKS, APKM and XAPK installation now starts with an AF summary showing the app icon, candidate and installed versions, package size, minimum and target Android APIs, and packaged processor architectures. Android still owns the final installation confirmation.
- File operations show a shared progress window with the current item, known byte and item totals, Cancel and Hide actions. Hidden work continues through a foreground notification with its own cancel action.
- Delete confirmations across local files, search and cleanup results, protected storage, Android document providers, remote servers, archives and Trash now show the selected names plus bounded file, folder and size totals before the destructive action is enabled.
- Long file lists and grids have a draggable side scroller, including local, category, remote, protected, document-provider, Trash and archive browsers.
- Installed-app information includes a direct link to that app's Android system settings. Shared confirmation windows now use the same adaptive AF header, dividers and wrapping action area.

## [0.34.0] - 2026-09-06

- Copying keeps the originals. Cut and paste removes a source only after its destination has been checked; skipped files and files changed during the operation stay at the source. Interrupted operations recover more safely, and a file created at the destination during copying or Save as is no longer silently overwritten.
- Web, FTP, WebDAV and phone-to-phone receiving now remember their own folders.
- Send another batch, or send files back, without pairing the phones again during the active session. Each transfer still starts only after choosing files and pressing Start.
- Upload uses the same roomy file picker as the rest of AF. Opening storage no longer stacks two dialogs on top of each other.
- Choose a private wallpaper from your gallery and adjust card transparency. Aura and Tokyo use more consistent colors, and dark-theme headings remain readable over a wallpaper. Several German home labels were corrected.
- Compatible APKS, APKM and XAPK bundles can show their app icon, open Android's installer for selected original parts, or extract those parts to a folder you choose. AF does not merge or re-sign apps, and extra OBB data is not installed automatically.
- Photo, music and video details live in the preview menu. Swipe an unzoomed photo left or right to change images, or swipe music artwork down to keep playing in the background. Video controls hide after seven seconds of inactivity; tap to bring them back, or swipe the edges to adjust volume and this window's brightness.
- The mini-player shows artwork, a progress ring and previous/next controls for supported local queues. Hold play/pause to stop playback, or use the visible Stop button. The controls wrap on narrow screens and with larger text.
- Fixed Filipino language selection and improved large-text headings, navigation labels and language settings on phones and tablets.

## [0.33.0] - 2026-09-05

- Background playback has pause, resume and stop controls inside AF, even after closing the file preview, as well as Android media controls. Non-repeating playback now ends cleanly, and failed playback does not leave a player running.
- Media and common action groups wrap naturally with longer translations and larger text. Video controls remain reachable on short screens, and several German, French and Arabic playback labels were corrected.
- Other apps can use AF's own local file picker through Android's Get content flow. It supports file-type filters and single or multiple selection, respects the AF lock, and returns read-only access only to the files you select.
- Added an optional red palette and a custom palette editor for accent, background and card colors. Text contrast is adjusted automatically; the default palette stays unchanged.
- Device cleanup now shows app icons and clearly labelled settings, uninstall and cache actions. Cache clearing remains in Android's own settings, and the duplicate old-media tab was removed from this dialog.
- Fixed app uninstall requests that did not open Android's confirmation screen. Returning from app settings refreshes cleanup results, and failed actions stay visible in the dialog.
- Opening or refreshing a local folder now starts at the actual first item in both list and grid view, even when the folder loads in stages. Going back still restores the previous scroll position.
- File-preview actions are grouped in the top-right menu, leaving more space for the file itself.
- Android document-provider create, rename, information and delete dialogs now use the same adaptive layout as the rest of AF.
- The phone-to-phone sender browses media and apps in pages and searches the whole indexed category. Selections stay with you between pages and searches; the existing 1,000-file limit applies to each transfer, not to browsing.
- The local folder picker has search, and category sorting now correctly applies descending order to every sort key.
- Files shared from another app go straight to the pairing screen. Preparing them no longer cancels itself, and private forwarding copies are cleaned up after closing or sending.
- The sender keeps category tabs in one scrolling row, puts select-all beside sorting and moves Open storage to the footer. Refreshing a page keeps its current files visible.
- Both phones can show a transfer's file list with individual sizes and progress. Finished files can be previewed without leaving the transfer screen; incomplete received files cannot be opened. The full receiver list needs this update on both phones, while transfers to older AF versions still work.

## [0.32.1] - 2026-09-05

### Added

- PDFs can be signed with a visible handwritten mark drawn by finger or stylus. The drawing can be reset, then placed on any page and moved or resized directly by its corner handle before using the existing safe Save or Save as workflow for phone and server files.
- Storage analysis now shows live file, folder, byte, duplicate-candidate, and checksum progress and can be stopped without waiting for the current scan to finish.
- Audio and video previews can move to the previous or next matching file, loop, change playback speed and volume, and keep audio playing through an Android foreground media notification.
- Android's share sheet can send files directly into AF's phone-to-phone sender, while the sender can browse storage, media, archives, APK files, and installed apps.

### Changed

- Sort order is remembered independently for local folders, Quick locations, remote folders, trash paths, and Android document-provider folders. An explicit refresh returns the current list to the top without breaking back-navigation scroll restoration.
- More creation, archive, trash confirmation, and automation dialogs now use AF's shared adaptive layout.
- Non-secret sharing choices and search-filter controls are saved automatically. Temporary passwords and pairing codes remain session-only.
- Archive creation offers compression levels where the format supports them and reports the scanned source size and file count without pretending to know the final compressed size in advance.
- XML, SVG, web, mobile, scripting, configuration, and additional programming-language files receive more accurate type recognition and icons.
- Phone-to-phone transfers show progress on both devices and support bounded recursive folders, including empty folders, while keeping their relative paths.

### Fixed

- Closing a browser screen now finishes its settings-saving workers, preventing old file lists from building up in memory when the screen is reopened.
- Android document-provider and cloud folders retain their tree permission while navigating into child folders; failed additions roll back only newly acquired permissions, and a stale slow response cannot replace the currently open folder.
- Cancelling duplicate analysis now interrupts checksum work instead of being swallowed as a failed hash.
- Selected symbolic links cannot bypass phone-transfer safety checks through early path canonicalization.
- APK signature verification uses the correct package-manager flag on Android 8, avoiding false update rejection on older supported devices.

### Safety

- Signing changes only the private working copy until the user explicitly saves it. Password-protected PDFs and PDFs that already contain a cryptographic signature are left unchanged, and the app clearly distinguishes a visible mark from a qualified electronic signature.
- AF does not claim to force a 5 GHz band or boost Android's radio; it opens the relevant system settings and explains that both phones and the system must support the selected band.

## [0.31.1] - 2026-09-04

### Fixed

- The phone-transfer video category now follows the selected interface language instead of showing a Lithuanian label in English.

## [0.31.0] - 2026-09-04

### Added

- Authenticated phone-to-phone transfers over a trusted local network, with QR or manual pairing and guided selection of files, apps, photos, videos, and music.
- AF File Manager integration with Android's system file picker, plus bookmarks for storage and cloud providers installed on the device.
- A cleanup manager for reviewing unused apps, available app-cache information, and old media without deleting anything automatically.
- Share actions for local files, archive entries, and staged app backups, together with working installed-app export and Android-owned uninstall confirmation.

### Changed

- Main lists now keep their top bars fixed and support pull-to-refresh at the top of the content.
- Quick locations and storage visibility/order are managed from display settings.
- Archive contents use AF's normal list/grid, selection, preview, and action model. Extraction now asks for a destination folder, including when only selected entries are extracted.
- Writable archives can be renamed, moved, or cleaned transactionally so a failed change preserves the original archive.

### Fixed

- Back from Downloads or a favorite opened from Files home now returns to Files home at the correct boundary.
- Network, archive, and creation forms no longer leave an unintended gap at the screen edge.

## [0.30.0] - 2026-09-03

### Changed

- Storage, Quick locations, Favorites, and Tags now remember their own display settings. Quick locations supports up to six columns, with icons aligned across short and long names.
- Small dialogs fit their content; longer forms still scroll and keep their actions above the keyboard. Tapping outside a dialog cancels without applying unfinished changes.

### Fixed

- WebDAV collection addresses keep their trailing slash. Safe redirects within the same server now work, including the `/dav/` redirect used by InfiniCLOUD.
- WebDAV errors show the HTTP status and useful connection or path guidance without exposing credentials. Connection help also uses the selected interface language.
- Opening a terminal from a root folder no longer closes the app. An active Root or Shizuku backend provides the terminal in that folder; unavailable access is explained clearly.
- Shizuku reconnects cleanly when its access mode is switched off and on again.
- Root folder discovery includes more device-specific entries when Android restricts ordinary directory listing.
- Folder-unavailable and unchanged-value labels no longer appear in Lithuanian when English is selected.

## [0.29.0] - 2026-08-31

### Added

- Dedicated Favorites and Tags browsers under a single Tools section on the Files home screen.
- Image zoom controls, continuous PDF page scrolling, and clearer video and audio playback controls.
- Quick access to favorite locations and viewing history from the active folder menu.
- Copy, move, tags, and favorite actions in each local file menu, plus an Add to favorites action for a multi-file selection.

### Changed

- Storage, Quick locations, and Tools now use a clearer three-row home layout with configurable list or grid presentation.
- Large forms, selectors, file information, connection setup, create, rename, transfer, tagging, sharing, and storage-selection windows now use AF's shared full-size dialog layout.
- Tab and file action menus now use consistent, descriptive icons, including a distinct Installed apps shortcut icon.

### Fixed

- Back from a root folder opened directly from Files home now returns to Files home instead of an unrelated storage screen.
- Media preview controls now remain usable without obscuring the viewed content.

## [0.28.0] - 2026-08-30

### Added

- Safe Cleanup can select duplicate copies in one action while always leaving one file from every verified duplicate group unselected.

### Changed

- When Android blocks direct enumeration of the system root, the normal browser now shows a bounded list of root entries that the device confirms exist and marks unreadable entries with a lock.
- The README is shorter and clearer about the project's personal origins, non-commercial license, and user responsibility.

### Fixed

- Back navigation from a directly opened protected `Android/data` subfolder now moves to its allowed parent before closing the protected-files browser.
- The protected-files Up action no longer attempts to navigate outside the active Root or Shizuku access boundary.

## [0.27.0] - 2026-08-29

### Added

- SD card and USB location badges for files that are actually stored on removable volumes.
- Real thumbnails and file-type icons in Cleanup Review.
- One action that analyzes internal storage and every currently connected SD card or USB drive together.
- Long-press and drag selection in both phone and server folders, including edge scrolling for longer lists.
- Per-item compression, explicit archive opening, and empty ZIP, 7Z, TAR, or TAR.GZ creation from the New item dialog.
- Calculated file and folder counts, combined size, and partial-scan warnings in the Information dialog for one or many selected items.
- Analyze actions for the current folder and for a selection containing files, folders, or both.
- Optional Aura, Tokyo, and Yin Yang color palettes.

### Changed

- Disconnected SD cards and USB drives are hidden instead of remaining as disabled placeholders, and the storage list refreshes when media is attached, removed, or the app resumes.
- Root storage opens in the normal file browser without requiring privileged mode; entries that Android cannot read are marked with a lock.
- Analysis and Cleanup Review cards use the same surface level as the storage overview.
- The Android status and navigation bars now follow the selected palette and use light or dark icons with the correct contrast.

### Fixed

- The New item dialog now shows the actual selected Folder, File, or Archive option.
- Opening a file from Cleanup Review now shows its normal preview and returns to the same cleanup screen afterward.
- Device UI diagnostics now use private temporary device storage and remove their XML hierarchy dump after capture instead of leaving files in shared phone storage.

## [0.26.0] - 2026-08-29

### Added

- 59 offline interface languages with English as the default, a searchable language picker, and right-to-left layout support for Arabic, Hebrew, Persian, and Urdu.
- A selectable Material Blue color palette for both light and dark themes. Existing palettes remain available and no palette is forced on the user.
- In-place folder browsing in Cleanup Review, including folder contents, calculated folder sizes, selection totals, retry handling, and normal back navigation.

### Changed

- Folder-size work in Cleanup Review now runs with bounded scans and cached results so large or inaccessible trees cannot block the interface indefinitely.
- Cleanup selection avoids overlapping parent and child entries, making the final delete preview clearer and safer.
- Privacy and third-party notices now explain how the bundled offline translations are produced and used. File names, paths, server names, and user-entered text are never translated.

### Fixed

- Fixed an Android-specific regular-expression incompatibility that could close the app during startup after multilingual support was added.

English and Lithuanian are maintained directly. The other bundled translations were generated offline and may still need corrections from native speakers.

[0.31.1]: https://github.com/sinegard/AF-File-Manager/compare/v0.31.0...v0.31.1
[0.31.0]: https://github.com/sinegard/AF-File-Manager/compare/v0.30.0...v0.31.0
[0.30.0]: https://github.com/sinegard/AF-File-Manager/compare/v0.29.0...v0.30.0
[0.29.0]: https://github.com/sinegard/AF-File-Manager/compare/v0.28.0...v0.29.0
[0.28.0]: https://github.com/sinegard/AF-File-Manager/compare/v0.27.0...v0.28.0
[0.27.0]: https://github.com/sinegard/AF-File-Manager/compare/v0.26.0...v0.27.0
[0.26.0]: https://github.com/sinegard/AF-File-Manager/compare/v0.25.4...v0.26.0
