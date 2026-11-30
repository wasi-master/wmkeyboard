package com.wasimaster.wmkeyboard.core.dictionaries

import com.wasimaster.wmkeyboard.core.prediction.PackedWordSet

/**
 * The English possessives a word list writes with a capital by mistake
 * (#1359).
 *
 * AOSP's four English lists hold thousands of possessives in capitals only:
 * `Separation's`, `Damage's`, `ULTIMATUM's`. Their base words, `separation`
 * and `damage`, are listed in small letters and never with a capital, so the
 * capital on the possessive is an accident of where the list was counted, and
 * it came out in the middle of a sentence.
 *
 * The same shape is also how those lists write real names whose base they
 * hold only as an ordinary word: `Marvel's`, `Surrey's`, `Musk's`. Nothing on
 * the device tells the two apart. The capitals file keeps no shape for a word
 * listed both ways either, so `apple`, whose `Apple's` is right, looks the
 * same there as `separation`. So this is a list of the bases that are
 * ordinary words, not a rule about every possessive, and a possessive it
 * leaves out is written as its word list has it.
 *
 * Made from the AOSP LatinIME en_US, en_GB, en_CA and en_AU lists (Apache-2.0,
 * Copyright (C) The Android Open Source Project): the bases all four write
 * only in small letters, less those that AOSP's French, Spanish, Italian or
 * Dutch list, or a dictionary of English, writes with a capital, those whose
 * possessive is common enough to be a name's (41 or more on AOSP's scale), and
 * those that reading what was left through found to be a name as well: a
 * person, a place, a people, a company, a product, or a title or character
 * known by that one word.
 */
internal object EnglishPossessives {

    private const val ENDING = "'s"

    private val bases: Set<String> by lazy { PackedWordSet.of(BASES.split(' ', '\n').toSet()) }

    /** Whether [key], lower case, is the possessive of an ordinary word. */
    fun isOrdinary(key: String): Boolean = key.endsWith(ENDING) && key.dropLast(ENDING.length) in bases

    private const val BASES = """abacus abattoir abhorrence abode abomination absolution abstinence abuse abyss accommodation
accreditation achiever acrophobia activism acumen adagio addax addend adequacy adieu admittance
advancement advocacy aerie aerodyne aeronautics affiliation affinity affirmation affray affront
afterburner aftershock agility agitator agony agouti agrarianism aider airhead airspeed airwave airway
aitch alabaster alacrity albumen aleph alfalfa alias alkali allegiance allergist allusion almoner alters
altruist amalgam amaranth amberjack ambit ambuscade amice amino ammo amnesia amoeba amour amplification
amusement anachronism anaemia anagram analog anathema anatomy anchovy andiron anesthesia anguish anhinga
anise ankh annatto annihilation anonym anticlimax antimony antiphon antiquarianism antique anxiety
apathy aphasia apparat apparel appetite applause apprenticeship aquaculture aquamarine aquanaut aquarist
aquatics arabesque arbour archfiend archimandrite ardor argol armament armchair armpit arousal arrest
arriviste arrogance arrowhead arson artillerist artillerymen artistry ascendancy ashtray assistance
assurance athletics atonement atrocity attention attire attrition aubergine auklet aunty automat
automata automation autoroute axemen axiom axman azimuth babbler babushka baccalaureate background
backslider backspace backstop baddy bagatelle bagel baggie baguette bailiwick bailor baiter baize bake
bakeshop balalaika balderdash baldric ballade baller ballyhoo baloney balsa balsam bandana bandwagon
baneberry banger bangle banter banzai baptistry barbecue barbel barbell barbwire bargain baric barkeep
barleycorn barnstormer barong baseline basenji baster battlefront battler baud bauxite bawn bayberry
bearskin beaux bedbug bedding bedlam beefcake beeline beep beige belladonna bellbird belting beltline
bencher beneficence benignity bequest beryllium bevel bibber bibliophile bicentennial bidet bighead
bigwig bile bilingualism bilker billion billon biltong binge bingo biohazard bioscience birdbath
birdbrain birddog birr birthmark birthright bisexual bisque bistre bite blabbermouth blackball blackcap
blackface blackfish blackfly blacking blacklight blackmail blackness blacksnake blah blame blancmange
blarney blase blasphemy bleacher bleep blend blenny blinder blindfold blink blinker blitzkrieg blockhead
bloodbath bloodshed bloodstock bloodstone blot blowfish blowfly blowhard blowtorch bluebell bluebook
bluebottle bluecoat bluegill bluegrass bluejacket bluejay bluenose bluepoint bluet bluffer blush
boathouse bobber bobbin bobble bobtail boffin bogwood boil bole bollard bolster bolter bombshell bonder
bondwoman bonefish bonehead bonesetter bonito boob booger booklist bookworm boor bootee bootie bootstrap
booty boozer bordello borderer borderland borderline boreal borsch bosket bottleneck bouquet bourse
bowfin bowstring boxcar boxwood braggart braincase brainchild brainpower brainstorm brakemen brandling
bravura brawl brawn breach breadfruit breadth breadwinner breakout breathing breccia brewing brim
brimmer brimstone briquet bris brisket brocade broiler bromo bronc brow bruiser brushwood buckaroo
buckhorn bucko buckshot buckskin buckwheat budgie buffet buffoon bugaboo build bulbul bulk bulkhead
bullion bullying bulwark bummer bumpkin bunko bunt buntline bunyip burdock burgee burial burka burp
burrawang bursary bushel busher buskin buttercup buzzsaw bwana cabalist cabana caber caboose cachalot
cackle cacophony cadger cadmium cahier cahoot caiman caitiff cakewalk calabash calamity calculus calico
calling cambia camlet camouflage canard canasta candela candelabra candlestick caner cannery cannonade
canvasback caplet cappuccino capriccio capybara caramel carat caravanserai carboy carding cardiology
caret carotene carpetbagger carrion carrot carrousel carthorse cartouche casaba casbah cassation casting
catalepsy cataloger catatonia catchpenny catchphrase catchpole cathedra catkin catwalk cauliflower caulk
cavalcade caveat cavemen celerity celiac centralist centralization cerise certifier chaffer chalcedony
chamfer chandelier changeover channeling chantry chaos chaperon charade chard charlock charnel
chatelaine chatterbox chatterer chauffer checkbook cheep chemic chenille chessmen chickweed chicle
chiffchaff chiffon chimaera chinquapin chirp chisel chit choirmaster chop chorale chowder chromium
chronograph chuckle chug chunder churchmen churn cinder cinnabar circlet circuitry circular circulator
circumstance cirrus citizenship cityscape clabber clamshell clang clank clansman clapper claptrap claret
clarification classicism classis claymore clearinghouse clef cleft clench cliffhanger clime clink
clipboard clod clot cloudburst cloudland clout cloverleaf clubfoot cluck clutter coater cobber cobble
cobweb cockeye cockle cocoanut cocoon codling coed cogito coiler colander coleslaw collage collegium
collusion colly colonnade comfrey commissar communique compassion compensation concentration
conchologist concordance concussion conduct confetti confidence conformity confrontation confusion
conglomeration congressmen conjoiner conk conman connexion consequence conservatorium consolation
constructivism containment contemplator contester continuation continuator contortionist contrast
conundrum convergence cooky cootie coppice cordite corduroy coriander cornstalk coronet corpus corral
correction correlation corruptor cosmetic cotillion cottonwood coulee counterattack counterblast
counterinsurgency coupler cowpuncher coz crabapple crabber crackle crackpot crag crambo cramp cranium
cranny crapper crapshooter crasher cravat craw crawfish crawlspace crayon craze crease creativity
credence cremator crematory creosote crepuscule crescendo crib crimp cringer cringle croak crock crosier
crossbreed crosscurrent crossroad crossway crotch crowner crucible crucifer crud cruncher cry crybaby
cubit cuke cultus cumin cumulus cupper cur curio curl curler cutie cutlery cutoff cuttle cyanide cygnet
cynosure dado dairyman dais dallier damage damask damnation damselfly dandelion dander dandruff
dashboard davit daybreak daze dazzle deadbeat deadeye deadfall deadlock dearie deary deathblow
deathwatch debauchery decadence decahedron decapitation decay deception decor default defiance deflation
delegacy delineator deliria delirium deliverance deliverer deluge delusion demeanor dementia demerit
democratization demoiselle demolition demoness demurral denim deodorant dependence depth descant
descriptivism desecration desolation despair desperation determinist detonation detour detox deuce
devastation devourer dew dewberry dhobi diablerie diadem diagnostic diamante diamondback diehard
diffusion digitalism digitiser dimmer dimwit dinar diplomatist direction directorship dirge disclosure
discothèque discount disinfectant disinformation dissection dissonance distaff distemper distortion
disturber divan diversity divertimento divot djellaba dockland documenter dodgem dogma dolour domination
donnybrook donut doorkeeper dope dork dose douceur dovecot dovecote dower downbeat downfall downside
downtowner dozer drag drape dread dreamland dredge drek drier driftwood drilling drizzle drool droop
dropout dropper druid drywall dubber ducat dud dudgeon dumper dunk dunlin dunner dunnock dunt dural
durbar durmast durra dusk dustbin dusting duvet dybbuk dyne eaglet earache earshot earthling earthstar
earwig earworm eating ebonite ebullition ecclesiologist echelon eclair eclat ecosphere edger
effectiveness efficacy eggplant egoist ejaculation elation electress electroshock elegance eliminator
ell ellipsis emancipator embankment embarrassment embrace embroiderer emoticon empathy empiricist
empyrean enchantment endocrinology endpoint entente enthusiasm entreaty entrepreneurship envy eparch
epicycle epigrapher epitome equalization equerry equilibrium equinox erbium ermine errata escapade
escapist essence esteem etcetera ethnology ethos eulogy euphoria eurocommunism euthanasia evangel
evangelism evasion evoker excellence excise excision exciter excluder expanse exploration exposure
exposé expressionist extender extermination eyebeam eyrie fabrication facet facto failing faille
failsafe fairness fairway fairyland fait faker fallback falsehood familiar farad farewell farfel
fashioner fatality fatback faubourg favor favour feaster feedback feint feldspar fellatio fen fennel
fertility fescue fete feverfew fiddlehead fieldmouse fifer figment filename fill filler fillip finality
finback finery finfoot fingerling finial finish finnan fiord firecrest firepower fireside firethorn
firetrap firewater fishbone fishcake fisheye fiver fix fizz fizzle flak flam flan flange flap flapjack
flasher flatiron flattery flaw flax flexo fling floe flogger floriculturist floss flotsam flue fluency
fluff flummery fluorine flurry flyboat flyleaf fodder foghorn folly fondue fontanelle footer footprint
footsie forehand foresight formalist formality fossicker foundress fourteen foxglove foxhole fractal
frappe freakout freehold freelance freethinker frenzy freshwater fretter fretwork fridge fright frill
frisk frond frosh frostbite froth fruitcake fruiterer frump fulmar fumble fume fumet funnel furnishing
furor furze fusilier fuss fustian futon futtock futurism futurist fuzz gabber gadfly gadwall gaff gainer
gait gaiter galah galingale gallimaufry gallop galloper gambol gamelan gammer ganja gape garderobe
garçon gash gasher gaslight gasp gateau gatecrasher gateman gawker gaze gazebo gazetteer gazpacho
generality generosity genii gentian gerbil getter gibber giblet gigabyte gigolo gigot gimlet gingham
gist glace glaciation glamour glaze glebe glide glimpse glint glister glitz gloaming glob globalist
globetrotter gloom glow gluttony gnarl gnatcatcher goad gob gobbler gobo godwit goethite gofer goggle
goldcrest goldfish goner goodie goodness goof gorger gorse gossamer gouge gouger gout grabber graft
grainer gramme grandeur granola granum grapple grater gratitude gravestone gravure gravy grayback
grazier greasepaint greave greed greenback greenery greenhead greenhorn greening greenlet greenling
greeter gribble gridiron grief grimace grimalkin grindstone gringo gripe gripper grist gristle groan
groat grommet groomer groover grosbeak grot grotesquery grouch groundling grout growl growler grudge
gruel grumble grump grysbok guacharo gudgeon guerdon guerilla guidance guildsman guillemot gulden gulley
gumdrop gunfire gunk gunmetal gunnery gunny gunshot gush gutta guzzler gynaecology gyp gypsum habanera
hackberry hackle haggler hail hairball hairpin hairspray hairstreak halibut hallo hammerer hammerlock
hamper handicap handicraft handicraftsman handshake hanger hangmen hanky harbinger harridan harrower
hash hasher haslet hassle hate hater haul haunter hazelnut hazer headgate headhunter headlock headmen
headroom headspace headway heartbreak hecatomb hedge hedgerow hellebore hellgrammite hellhole hellhound
hemicycle henna hepcat heresy hexagon heyday hiccup hieroglyph highball highlighter highwaymen hinge
hint hinter hipshot historiographer hitcher hoagie hoatzin hocker hoedown hogger holdfast holystone
homebody homebuilder homecoming homelessness honer honeybun honeydew honeymoon honeysuckle hoof hoofer
hooky hooray hoot hootenanny hopscotch horsepower horseshoe hospitality hotdog hothead hotshot houri
housecat houseguest housekeeping housel houseworker hoyden hubby hubcap huddle hug hula humanism humbug
humidor hummus hump humus hunk huntsmen hurdle hurry hussy hydrate hydrology hydrophobia hygiene
hygienist hype hypermarket hypocrisy hysteria ibis icebox icemen icepick icicle idler ihram illumination
imagism imamate imbecile immersion immolation immunity impedimenta imperator impetigo implosion
incantation incentive inclusion income incompetent indecision indignation indulgence inertia
infallibilism infamy infidelity infield infiltrator influence influencer info infotainment infusion
ingot iniquity inkle inkwell innervation innuendo insanity inset insomnia inspection inspectorate
instrumentality intent intention interfacing intermediate interneuron intrigue intuitionism iota
ironbark ironist ironstone irony irradiation isocracy jabber jabot jacamar jackdaw jackrabbit jailbait
jambalaya jambo jargon jarrah jawbone jawbreaker jennet jetsam jiggle jingo jitney jitterbug jobber jog
jokester jonquil jotter jour joust jouster jowl joyless joyride judgement judicature juke julep jumpsuit
jurisprudence jus kaftan kahuna kakapo kaleidoscope karat kava kebab keepsake keeshond keffiyeh keister
kelp keno kepi kerosene ketchup keyhole keypunch kibosh kickback killjoy kilobyte kilowatt kilt kimchee
kindness kingbird kingbolt kitsch kloof klutz knap knuckle knucklehead knur knurl kook kraal krona
kroner kudu kulak kunzite labdanum labeler labia lace lacuna laddie ladybird lag lakh lament laminate
lamping lamplighter landaulet landslide lansquenet lanyard lap larceny larch lard lardon lasagna lath
latitude latte latten laugh laughing lavender lazuli leak leap leasing leaven leaving ledge leeway
legalism leisure lemonade leotard lettuce leveler leveller levitation lib libertine licking lied lieder
lieu lifer liking lilac limp limper limpkin lineback linguini linguistics linkage linseed lint lip liter
literacy litre litterbug loadstone loam lockjaw locus lodestar loganberry login logistics loin longboat
longhair loophole loss lotion loudmouth lovey lowdown lowland lowlander lowlife lucre lummox lunacy
lunch lunk lurker lust luster luting luxury lye macaroon macer machination machismo madcap madder
madhouse magenta mahjong maillot maisonette malaise malamute malarkey malice malting mambo mammie
manciple mandamus mandola mandril mandrill mane mangler manhunt manicure manner mannerism manse
manslaughter mantilla manumission marabou margin markdown marmalade marsupial marzipan masculinity
masher masjid masonry masquerade mastery matchstick matey mathematics mating mattock mauler mauve
mayonnaise mayoress meadowland meanie meantime meatball meathead medevac medico medlar megabyte megalith
megaphone megaton melange melodist meltdown melter menage menagerie mender menhaden menstruation
mentalist meow merganser merrymaking mesmerism metamorphosis meteorology metrology middy midwifery
midyear mignonette migration milkmen milksop milling millstone mineralogy minicab minicar minim minimus
mire mischief misery misfit misfortune missal mitten mitzvah mobility mobilization moccasin mocker
mockery modernization moire molder monarchist monocle monograph monolog monotone moocher moola moonbeam
mooring moppet morale morgue morn morsel mortem mortification mortis mortmain motivator motoring
moulding mourning mousehole mouser mozzarella muck mudcat mudpuppy muff muffler muleteer multiplex
mumble mumbo mummery muncher mung muntjac muppeteer murk murmur mush musicale muslin mutton myopia
mythos mêlée nacre naif naivety naker namer nanosecond napalm nape naphtha napkin narcotic
naturalization nausea nay neatherd necessity needler neophobia nervosa netherworld netting neurosurgery
newspapermen newswoman nibbler nicker nightfall nightlight nightwalker nihil ninny ninth nitpicker
nodder noddle nomenclature nonet nonsense nonviolence noogie nosebleed noser novelette nub nudie
nullifier numskull nymphet nympho objectivity obsession oceanarium oceanography ochre ocker octant
octavo octogenarian oddball okra oleander olefin oleo olla ombudsperson oncology onomatopoeia oolong
openwork optimum orangewood oregano orgasm orgy ornithology osmosis ouster outrage outrider outsourcer
ouzel overbite overdose overdrive oversight owlet oxidizer oysterman ozone pacesetter pacification
padishah padrone paganism painkiller paisano pajama paleface paleontology paling pallbearer palomino
palooka panjandrum pantheism pantry papaw papaya pappi paprika papyrus parachuter paralyzer
parapsychologist parasol pardon parenthood parfait pariah parka parlour parole partlet pathology
patisserie patroller patter paw pawl pawnshop pawpaw payback payday pecker pedagogue pedant pedicab
pedicle pedigree peep peewit pelt penance penetration pennant pennyroyal penumbra peony peppercorn
pepperoni percenter percept perfumery pergola pericardium periwinkle perk perspectivism persuasion
pestilence petard petrochemical petroglyph pewter phantasma phantasmagoria pharmacology pharmacopoeia
phenobarbital phlegm phonogram physics physiognomy physiology pickax pickle picklock picnic picotee
pieces pigpen pikelet piker pillow pinfold pinnacle pinon pinscher pintail pinwheel pipit pique
pistachio pitchblende pitter pivot pixy piñata plait plankton plat platypus playgoer playmate playroom
plaything playtime pleaser pleat plebe pledger plenty plethora plink plod ploughmen plowshare ploy pluck
plucker plunderer plunger plush plutocracy pock pointing poisoner polio polje polka pollex polloi
pollywog polonaise polygamist polyglot pomp pontoon poof popcorn pore porker porno pornographer porridge
porterhouse portraiture poser postie postmortem potage potluck poverty powderhouse praise praline prance
praxis precedence precept predication prejudice presbyopia presbyter presence preserver presidium pretor
preview prexy pricer pricket prig primero priori priss procrastinator prod progress promethium promise
prong propane proportion propulsion prosciutto prospectus provenance provisioner provocateur proximity
psychosis puffbird pull pumper pumpkin punchbowl puncheon puncher punctuality punctuation punt pupa
purifier purism purity purl purlieu purslane purview push pushbutton pussycat puttee pyromaniac quadriga
quadruplex quale quandary quarantine quarrel quart quayside quean quencher quicksand quid quietism quilt
quire quirt quiver quizmaster radiolarian radish radius rafter ragamuffin ragtag ragweed ragworm
raincoat rainmaker rainwater raise raisin raison rampage rampart ramrod ranchero rancour rant ranter
rapine rapport rasher raspberry rata ratel rationale rattan rattler rattletrap rattrap rave razorbill
razzle reach realty reaver rebirth rebounder rebuttal recitalist reckoning reclamation recliner recon
reconciliation reconnaissance recovery rectifier recto rectorate redbird redbud redcoat redfish redneck
redshirt redtop reflexology regalia regeneration rehab rein reliquary remorse remover rendezvous
renovator renunciation repair repertory repo repose reprisal repulsion rerun reservist resettlement
resonance respect responsibility restatement retirement retribution retrieval retrospect reveille
reveller reverb reverie rhizome rho rhomb rickrack rickshaw ricochet ricotta riddance righter ringside
ripcord riptide roader roamer rocketry rollbar romp rondelle rooter rosary rosebush rosin rot rotgut
roti rotter roulette roundtable rouser rout rubdown ruckus ruination rumble rundown rung runnel runt
rupee rusher sabot sackbut sacker sacrilege safeguard sagacity sagebrush sagger sago saguaro salaam
salami saluki sambar samizdat samovar sanction sanctity sanctum sandal sandalwood sandbox sandpiper
sandstorm sandworm sanitation santon sarabande sass satin sativa savory sawhorse scald scalper scamp
scamper scampi scare scatterbrain scent schemer schist schizo schlock schmaltz scholasticism scientism
scintilla sconce scorcher scorn scouter scramble scrapyard scratch screamer scree screwball scrimmage
scrounger scruff scrupulosity scrutinizer scuba scullion scum scunner scuttle scythe seacoast seafoam
seafood seahorse seashore seating seaward secularist segregation selectman selenium sellout selvage
semen seminarist sensation separation separatist sepia septum sequitur seraphim serendipity serow
serviette servitor setback severance severity sexism shaddock shaitan shake shame shampoo shanny shaper
sharer sharper shave sheath sheepdog shekel sherbet shibboleth shinbone shindig shipshape shipway
shithead shivaree shoeshine shofar shook shoppe shopping shortcake shorthair shout shoveler shover
showbread showcase showdown showoff shriek shuck shudder shuffler sickness siesta sifter sigil signore
signpost signum silage silencer silicate sillabub silt silverfish silverweed simile similitude simony
simulacrum sinecurist sirocco sisal siskin sixpence size skipjack skirl skua skulduggery skyhook
skylight skywalk skywriter slag slant slap slapstick slasher slaughterer sleepyhead sleight slight slip
slipper slipstream slowdown slowpoke sludge slumber slusher smasher smear smegma smell smidgen smiler
smock smokescreen smut snafu snark snarl snatch sneak sneer sneeze snigger snit snoozer snort snot
snowdrop snowfall snowshoe snuggle soapwort socializer sockeye sofa softy solitaire solitude solstice
songster souvenir sower spall spangle sparkplug spate speakeasy spearmint speedball spellbinder spiker
spinnaker spinney spirea spiritism spital spittle splashdown splasher splatter spoilsport spoofer spook
spoonful spoor sportswear spotlight spouter sprat sprig springboard sprocket sprout spunk squalor squawk
squeak squealer squinch squint squirt stabber stacker stager stakeout stampeder standardization stander
standstill stapler starboard starer starveling stateside stave steakhouse stealer stealth steamroller
steeplejack stench stencil steno stereovision stickler stigma stile stinko stirrer stirrup stob stocking
stoma stonefish stoop storage storax straggler straightener stratum stray streamline streetlight strife
strikeout striver strobe stroller strongmen strutter strychnine stucco stunner stutter stylite subduer
subsistence suburbanization subversion succor suffocation suffragette suitcase sumac summertime sunbird
sunburst sundowner sunstone supervision suplex supremo surd surrender sustainability swag sward swash
swatter sweat sweatshop sweetie sweetness swell swig swill swindle swindler swiper swirl swish
switchgear swoon swoop sycamore symbolic symmetry sympathy synch synchro synergy syzygy tabula tack taco
tact taiga tailer taillight tailspin talc tallow tallyman tamale tamarind tamarisk tambour tangle tanka
tanning tantrum tapioca tapping tarantella tare tarnation tarring tarsia taste tatterdemalion tatting
tattler taunt taupe taxonomy teabag teak tear teaser teatime teazle technocracy technocrat teener teg
tektite telecommunication tempeh temper tempera tempore tendril tenon tenpenny tenpin tension tepee
theatregoer theocracy theocrat theta thicket thighbone thinner thirst thirty thistledown thong thorax
thrashing threadfin threshold thrift thrill throttle throwback thrum thrust thump thunderclap
thunderhead thunderstone thyme thyrse tickle tiddler tideland tilapia timberline tinkle tinning tippet
titty toccata toffee tog toga toile tolerance tomtit toner tonner toolbox toolshed toot toots toper
topsail topside topspin torchlight torero tortilla tortoiseshell tote touchwood tourmaline tourniquet
toxicology toyon traction trainmen tramper trampoline transfer transfusion transgression transparency
trapdoor trash treason trefoil trellis tremor trencher tribulation trickle tricolor tricorn trifle trill
trillion trindle triphammer triple tripper tripwire triune trivet trivia trogon troller tropic trot
troubleshooter trouper trousseau truant truce trucking trunnion trusty tryst tsardom tubber tucket
tumble tumbler tumult tuque turaco turbulence turnaround turnkey twang tweak tweaker tweeny tweeter
twerp twit twitcher tyke typhoid typography tyro ubiquity uhlan ultimatum ultramarine ultrasound unction
underbelly undersecretary unionism unreality upholstery upkeep uproar upshot upwelling urge urticaria
usherette vacancy vacation valetudinarian vamp vanadium vanilla varsity veal vegetarian velour vena
vengeance venison ventriloquism venturer vibrato vicarship vigilance vigor vindication vindicator
violence vireo viscountess visitation vitality vitriol vivarium vivisection vocation voce voiceprint
volley volost voodoo waffle wagtail waif wail wainscot waker walkabout wallflower wallop wallpaper
warehouseman warehousemen warhorse warmer warning warpaint warpath wart washout waster watermark
waterside waxbill waxwing waybill wayside weal weaponeer weatherman weathermen weathervane weave webbing
webfoot wedlock weedkiller weenie weeper weft weirdo welcome welfare welkin wellness welter wench whammy
whang wheatear wheelhouse wheelie wheelman whelp whew whiff whimbrel whimsy whiplash whippoorwill
whiptail whirl whish whisker whisper whist whitecap whitener whiteout whitethroat whittler wholesale
whoop wicket wig wiggler wigwam wildflower wimple windfall windjammer windup winemaster winker wireless
wireman wiseacre wisecrack witchery withe woe wolfer wolfhound wolfsbane woodchopper woodcraft woodlore
wooer wordplay workbench worrier wrench wriggler wurst xenophobe yachtsman yachtswoman yaw yay yellow
yellowbird yellowhammer yodeler yogh yokel zarf zeal zealot zemstvo zigzag zilch zillion zinger zit
zoology zoon zoophilia éclair élan épée"""
}
