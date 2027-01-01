# Replacement sources, Dec 30, 2026

Three sources send no stories. Two more send stories that never open in the reader. Nikhil asked for replacements for the first three. His rule of Nov 5 covers the other two: a source whose stories don't open goes.

**How it was checked.** 91 feeds were fetched from this Mac with the server's own parser and User-Agent. The best ones went through production's reader, two or three recent stories each. The feed address itself was also tried from Cloudflare. All five picks went in the same day, as 3.10.0, on Nikhil's go.

## Picks

| Out | Tab | In | Feed | Checked |
|-|-|-|-|-|
| Positive News (403 on the feed) | Feel Good | The Optimist Daily | https://www.optimistdaily.com/feed/ | 10 a week, photos in the feed, 3 of 3 opened |
| Kotaku (403) | Entertainment | Eurogamer | https://www.eurogamer.net/feed | 21 this week, photos in the feed, 3 of 3 opened |
| Frommer's (403) | Travel | Go World Travel | https://www.goworldtravel.com/feed/ | 10 a week, photos in the feed, 3 of 3 opened |
| A.V. Club (reader refused) | Entertainment | IndieWire | https://www.indiewire.com/feed/ | 12 a week, no photos in the feed (the cron finds them), 2 of 2 opened |
| Times of India (reader refused) | India | The Indian Express | https://indianexpress.com/section/india/feed/ | about 27 a day, photos in the feed, 2 of 2 opened now and 3 of 3 in November |

Extras at the end that the reader now drops:
- The Optimist Daily ends with "Support The Optimist Daily so we can fill 2027 …" and "Become an Emissary …".
- Go World Travel ends with a line about adding it "as a preferred source on Google".
- The Indian Express ends with a "Live Updates" list.

## Working again

GeekWire, The Robot Report, Atlas Obscura and NASASpaceflight refused the reader on Dec 28. Two stories from each were tried on Dec 30 and all opened.

## Others that opened

- Feel Good: Good Good Good (5 a week, some weekly roundups), The Better India (many gardening tips), My Modern Met (art and design).
- Games: Game Informer, Rock Paper Shotgun, PC Gamer and GamesRadar (the last two send 50 items a week with many lists).
- Travel: AFAR (mostly lists, which our labels drop), Outside's adventure travel feed (5 a week), Backpacker (gear and hiking).
- Film and TV: Slashfilm, TheWrap, Deadline, Den of Geek, The Hollywood Reporter, NPR Culture, Vulture, Collider.

## Didn't work

- The reader is refused: VGC, RogerEbert.com.
- The feed is refused or gone: Destructoid, Fodor's, Travel + Leisure, Lonely Planet, Rick Steves, National Geographic Travel, Thrillist, Time Out, Euronews, Culture Trip and others.
- Too few stories: Nice News, Yes! Magazine, InspireMore, Tank's Good News, GameSpot, Wanderlust, Nomadic Matt, Adventure.com.
